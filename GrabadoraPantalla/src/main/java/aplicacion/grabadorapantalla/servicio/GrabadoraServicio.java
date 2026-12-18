/*
 * Orquesta hilo/scheduler, estado y exportador
 */
package aplicacion.grabadorapantalla.servicio;

import aplicacion.grabadorapantalla.captura.CapturadorPantalla;
import aplicacion.grabadorapantalla.captura.CapturaException;
import aplicacion.grabadorapantalla.config.ConfiguracionGrabacion;
import aplicacion.grabadorapantalla.exportacion.ExportacionException;
import aplicacion.grabadorapantalla.exportacion.ExportadorGrabacion;
import aplicacion.grabadorapantalla.modelo.EstadoGrabacion;
import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 *
 * @author Alan
 */
public class GrabadoraServicio {

    public interface OyenteGrabacion {
        void alCambiarEstado(EstadoGrabacion nuevoEstado);
        void alCapturarFrame(int totalFrames);
        void alOcurrirError(String mensaje, Throwable causa);
    }

    @FunctionalInterface
    public interface FabricaExportador {
        ExportadorGrabacion crear(ConfiguracionGrabacion configuracion) throws ExportacionException;
    }

    private final CapturadorPantalla capturador;
    private final FabricaExportador fabricaExportador;
    private final OyenteGrabacion oyente;

    private final AtomicInteger contadorFrames = new AtomicInteger(0);
    private volatile EstadoGrabacion estadoActual = EstadoGrabacion.LISTO;
    private ExecutorService scheduler;
    private ConfiguracionGrabacion configuracionActual;
    private ExportadorGrabacion exportadorActual;

    public GrabadoraServicio(
            CapturadorPantalla capturador,
            ExportadorGrabacion exportadorFijo,
            OyenteGrabacion oyente) {
        this(
                capturador,
                config -> Objects.requireNonNull(exportadorFijo, "El exportador no puede ser nulo."),
                oyente
        );
    }

    public GrabadoraServicio(
            CapturadorPantalla capturador,
            FabricaExportador fabricaExportador,
            OyenteGrabacion oyente) {
        this.capturador = Objects.requireNonNull(capturador, "El capturador no puede ser nulo.");
        this.fabricaExportador = Objects.requireNonNull(fabricaExportador, "La fábrica de exportadores no puede ser nula.");
        this.oyente = oyente; // Puede ser null si no se requiere callback
    }

    public synchronized void iniciar(ConfiguracionGrabacion configuracion) {
        Objects.requireNonNull(configuracion, "La configuración no puede ser nula.");

        if (estadoActual != EstadoGrabacion.LISTO) {
            return;
        }

        this.configuracionActual = configuracion;
        this.contadorFrames.set(0);

        try {
            this.exportadorActual = fabricaExportador.crear(configuracion);
            this.exportadorActual.iniciarSesion(configuracion.getCarpetaSalida());
        } catch (ExportacionException e) {
            this.exportadorActual = null;
            notificarError("No se pudo iniciar la sesión de exportación.", e);
            cambiarEstado(EstadoGrabacion.LISTO);
            return;
        }

        cambiarEstado(EstadoGrabacion.GRABANDO);

        scheduler = Executors.newSingleThreadExecutor(r -> {
            Thread hilo = new Thread(r, "hilo-captura-pantalla");
            hilo.setDaemon(true);
            return hilo;
        });

        scheduler.submit(this::bucleCaptura);
    }

    public synchronized void detener() {
        if (estadoActual != EstadoGrabacion.GRABANDO) {
            return;
        }

        cambiarEstado(EstadoGrabacion.DETENIENDO);

        if (scheduler != null) {
            scheduler.shutdown();
            try {
                scheduler.awaitTermination(1, TimeUnit.DAYS);
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            } finally {
                scheduler = null;
            }
        }

        try {
            if (exportadorActual != null) {
                exportadorActual.finalizarSesion();
            }
        } catch (ExportacionException e) {
            notificarError("Ocurrió un problema al finalizar la sesión de exportación.", e);
        } finally {
            exportadorActual = null;
            cambiarEstado(EstadoGrabacion.LISTO);
        }
    }

    private void bucleCaptura() {
        long periodoNanos = TimeUnit.SECONDS.toNanos(1) / configuracionActual.getFps();
        long siguiente = System.nanoTime();
        while (estadoActual == EstadoGrabacion.GRABANDO && !Thread.currentThread().isInterrupted()) {
            long restante = siguiente - System.nanoTime();
            if (restante > 0) {
                java.util.concurrent.locks.LockSupport.parkNanos(restante);
                if (Thread.currentThread().isInterrupted()) break;
            }
            ejecutarCicloCaptura();
            siguiente += periodoNanos;
            // Si captura/codificación excedió el periodo, omite el atraso sin capturar en ráfaga.
            if (siguiente < System.nanoTime()) siguiente = System.nanoTime() + periodoNanos;
        }
    }

    private void ejecutarCicloCaptura() {
        if (estadoActual != EstadoGrabacion.GRABANDO || configuracionActual == null || exportadorActual == null) {
            return;
        }

        int siguienteNumero = contadorFrames.get() + 1;
        try {
            FrameCapturado frame = capturador.capturar(
                    siguienteNumero,
                    configuracionActual.getAreaCaptura()
            );
            exportadorActual.exportarFrame(frame);
            contadorFrames.incrementAndGet();
            notificarFrameCapturado(siguienteNumero);
        } catch (CapturaException | ExportacionException e) {
            notificarError("Error durante la captura/exportación del frame #" + siguienteNumero, e);
            detenerEnFallo();
        }
    }

    private void detenerEnFallo() {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdownNow();
        }
        try {
            if (exportadorActual != null) {
                exportadorActual.finalizarSesion();
            }
        } catch (ExportacionException ignored) {
            // Ya se notificó el error principal al oyente
        } finally {
            exportadorActual = null;
        }
        cambiarEstado(EstadoGrabacion.LISTO);
    }

    private void cambiarEstado(EstadoGrabacion nuevoEstado) {
        this.estadoActual = nuevoEstado;
        if (oyente != null) {
            oyente.alCambiarEstado(nuevoEstado);
        }
    }

    private void notificarFrameCapturado(int totalFrames) {
        if (oyente != null) {
            oyente.alCapturarFrame(totalFrames);
        }
    }

    private void notificarError(String mensaje, Throwable causa) {
        if (oyente != null) {
            oyente.alOcurrirError(mensaje, causa);
        }
    }

    public EstadoGrabacion getEstadoActual() {
        return estadoActual;
    }

    public int getTotalFramesCapturados() {
        return contadorFrames.get();
    }

    public ExportadorGrabacion getExportadorActual() {
        return exportadorActual;
    }
}
