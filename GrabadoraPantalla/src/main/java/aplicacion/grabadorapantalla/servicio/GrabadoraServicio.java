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
import java.util.concurrent.ScheduledExecutorService;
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
    
    private final CapturadorPantalla capturador;
    private final ExportadorGrabacion exportador;
    private final OyenteGrabacion oyente;

    private final AtomicInteger contadorFrames = new AtomicInteger(0);
    private volatile EstadoGrabacion estadoActual = EstadoGrabacion.LISTO;
    private ScheduledExecutorService scheduler;
    private ConfiguracionGrabacion configuracionActual;
    
    public GrabadoraServicio(
            CapturadorPantalla capturador,
            ExportadorGrabacion exportador,
            OyenteGrabacion oyente) {
        this.capturador = Objects.requireNonNull(capturador, "El capturador no puede ser nulo.");
        this.exportador = Objects.requireNonNull(exportador, "El exportador no puede ser nulo.");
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
            exportador.iniciarSesion(configuracion.getCarpetaSalida());
        } catch (ExportacionException e) {
            notificarError("No se pudo iniciar la sesión de exportación.", e);
            cambiarEstado(EstadoGrabacion.LISTO);
            return;
        }

        cambiarEstado(EstadoGrabacion.GRABANDO);

        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread hilo = new Thread(r, "hilo-captura-pantalla");
            hilo.setDaemon(true);
            return hilo;
        });

        long intervaloMs = configuracion.calcularIntervaloMillis();
        scheduler.scheduleWithFixedDelay(
                this::ejecutarCicloCaptura,
                0L,
                intervaloMs,
                TimeUnit.MILLISECONDS
        );
    }
    
    public synchronized void detener() {
        if (estadoActual != EstadoGrabacion.GRABANDO) {
            return;
        }

        cambiarEstado(EstadoGrabacion.DETENIENDO);

        if (scheduler != null) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(3, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            } finally {
                scheduler = null;
            }
        }

        try {
            exportador.finalizarSesion();
        } catch (ExportacionException e) {
            notificarError("Ocurrió un problema al finalizar la sesión de exportación.", e);
        } finally {
            cambiarEstado(EstadoGrabacion.LISTO);
        }
    }

    private void ejecutarCicloCaptura() {
        if (estadoActual != EstadoGrabacion.GRABANDO || configuracionActual == null) {
            return;
        }

        int siguienteNumero = contadorFrames.incrementAndGet();
        try {
            FrameCapturado frame = capturador.capturar(
                    siguienteNumero,
                    configuracionActual.getAreaCaptura()
            );
            exportador.exportarFrame(frame);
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
            exportador.finalizarSesion();
        } catch (ExportacionException ignored) {
            // Ya se notificó el error principal al oyente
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
}
