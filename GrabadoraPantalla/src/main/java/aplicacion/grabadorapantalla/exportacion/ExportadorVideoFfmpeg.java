package aplicacion.grabadorapantalla.exportacion;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

public class ExportadorVideoFfmpeg implements ExportadorGrabacion {

    private static final DateTimeFormatter FORMATO_SESION =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final String rutaEjecutableFfmpeg;
    private final int fps;
    private final boolean eliminarFramesTemporales;

    private Path carpetaSesionActual;
    private Path carpetaFramesActual;
    private Path archivoVideoSalida;
    private int framesEscritos;

    public ExportadorVideoFfmpeg(int fps) {
        this("ffmpeg", fps, true);
    }

    public ExportadorVideoFfmpeg(String rutaEjecutableFfmpeg, int fps, boolean eliminarFramesTemporales) {
        if (fps <= 0) {
            throw new IllegalArgumentException("Los FPS deben ser mayores a 0.");
        }
        this.rutaEjecutableFfmpeg = Objects.requireNonNull(
                rutaEjecutableFfmpeg, "La ruta de ffmpeg no puede ser nula."
        );
        this.fps = fps;
        this.eliminarFramesTemporales = eliminarFramesTemporales;
    }

    @Override
    public void iniciarSesion(Path carpetaBase) throws ExportacionException {
        Objects.requireNonNull(carpetaBase, "La carpeta base de salida no puede ser nula.");

        String nombreSesion = "sesion_" + LocalDateTime.now().format(FORMATO_SESION);
        this.carpetaSesionActual = carpetaBase.resolve(nombreSesion);
        this.carpetaFramesActual = carpetaSesionActual.resolve("frames");
        this.archivoVideoSalida = carpetaSesionActual.resolve("grabacion.mp4");
        this.framesEscritos = 0;

        try {
            Files.createDirectories(carpetaFramesActual);
        } catch (IOException e) {
            throw new ExportacionException("No se pudo crear la carpeta temporal de frames: " + carpetaFramesActual, e);
        }
    }

    @Override
    public void exportarFrame(FrameCapturado frame) throws ExportacionException {
        Objects.requireNonNull(frame, "El frame no puede ser nulo.");
        if (carpetaFramesActual == null) {
            throw new ExportacionException("No hay una sesión de video iniciada.");
        }

        String nombreArchivo = String.format("frame_%06d.png", frame.getNumeroFrame());
        Path destino = carpetaFramesActual.resolve(nombreArchivo);

        try {
            boolean escrito = ImageIO.write(frame.getImagen(), "png", destino.toFile());
            if (!escrito) {
                throw new ExportacionException("No se pudo escribir el frame PNG: " + destino);
            }
            framesEscritos++;
        } catch (IOException e) {
            throw new ExportacionException("Error al guardar frame temporal: " + destino, e);
        }
    }

    @Override
    public void finalizarSesion() throws ExportacionException {
        if (carpetaSesionActual == null) {
            return;
        }

        try {
            if (framesEscritos == 0) {
                throw new ExportacionException("No se capturó ningún frame para generar el video.");
            }

            ejecutarFfmpeg();

            if (eliminarFramesTemporales) {
                borrarDirectorioRecursivo(carpetaFramesActual);
            }
        } finally {
            this.carpetaFramesActual = null;
        }
    }

    private void ejecutarFfmpeg() throws ExportacionException {
        String patronEntrada = carpetaFramesActual.resolve("frame_%06d.png").toString();
        String salidaMp4 = archivoVideoSalida.toString();

        ProcessBuilder pb = new ProcessBuilder(
                rutaEjecutableFfmpeg,
                "-y",
                "-framerate", String.valueOf(fps),
                "-i", patronEntrada,
                "-c:v", "libx264",
                "-pix_fmt", "yuv420p",
                salidaMp4
        );
        pb.redirectErrorStream(true);

        StringBuilder salidaConsola = new StringBuilder();
        try {
            Process proceso = pb.start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proceso.getInputStream()))) {
                String linea;
                while ((linea = reader.readLine()) != null) {
                    salidaConsola.append(linea).append(System.lineSeparator());
                }
            }

            int codigoSalida = proceso.waitFor();
            if (codigoSalida != 0) {
                throw new ExportacionException(
                        "FFmpeg finalizó con código " + codigoSalida + ".\nDetalle:\n" + salidaConsola
                );
            }
        } catch (IOException e) {
            throw new ExportacionException(
                    "No se pudo ejecutar FFmpeg ('" + rutaEjecutableFfmpeg + "'). Verifica que esté instalado y en el PATH.",
                    e
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExportacionException("La generación del video fue interrumpida.", e);
        }
    }

    private void borrarDirectorioRecursivo(Path directorio) {
        if (directorio == null || !Files.exists(directorio)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(directorio)) {
            walk.sorted(Comparator.reverseOrder())
                    .forEach(ruta -> {
                        try {
                            Files.deleteIfExists(ruta);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException ignored) {
        }
    }

    public Path getArchivoVideoSalida() {
        return archivoVideoSalida;
    }

    public Path getCarpetaSesionActual() {
        return carpetaSesionActual;
    }
}