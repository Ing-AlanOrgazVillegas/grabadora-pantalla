package aplicacion.grabadorapantalla.exportacion;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/** Codifica el video en directo y escribe frames raw BGR a FFmpeg por stdin. */
public class ExportadorVideoFfmpeg implements ExportadorGrabacion {

    private static final DateTimeFormatter FORMATO_SESION = new DateTimeFormatterBuilder()
            .appendPattern("yyyyMMdd_HHmmss_SSS").toFormatter();
    private final String rutaEjecutableFfmpeg;
    private final int fpsObjetivo;
    private Path carpetaSesionActual;
    private Path archivoVideoSalida;
    private Process proceso;
    private OutputStream entradaVideo;
    private Thread lectorErrores;
    private final StringBuilder salidaErrores = new StringBuilder();
    private int ancho = -1;
    private int alto = -1;
    private long instanteInicioNanos = -1L;
    private long framesEscritos;
    private BufferedImage ultimoFrame;

    public ExportadorVideoFfmpeg(int fpsObjetivo) { this("ffmpeg", fpsObjetivo, true); }

    /** Se conserva la firma anterior por compatibilidad. Los frames temporales ya no se crean. */
    public ExportadorVideoFfmpeg(String rutaEjecutableFfmpeg, int fpsObjetivo, boolean eliminarFramesTemporales) {
        if (fpsObjetivo <= 0) throw new IllegalArgumentException("Los FPS deben ser mayores a 0.");
        this.rutaEjecutableFfmpeg = Objects.requireNonNull(rutaEjecutableFfmpeg, "La ruta de ffmpeg no puede ser nula.");
        this.fpsObjetivo = fpsObjetivo;
    }

    @Override public synchronized void iniciarSesion(Path carpetaBase) throws ExportacionException {
        Objects.requireNonNull(carpetaBase, "La carpeta base de salida no puede ser nula.");
        try {
            Files.createDirectories(carpetaBase);
            synchronized (salidaErrores) { salidaErrores.setLength(0); }
            String nombre = "sesion_" + LocalDateTime.now().format(FORMATO_SESION);
            carpetaSesionActual = carpetaBase.resolve(nombre);
            Files.createDirectory(carpetaSesionActual);
            archivoVideoSalida = carpetaSesionActual.resolve("grabacion.mp4");
        } catch (IOException e) {
            throw new ExportacionException("No se pudo crear la carpeta de sesión.", e);
        }
    }

    @Override public synchronized void exportarFrame(FrameCapturado frame) throws ExportacionException {
        Objects.requireNonNull(frame, "El frame no puede ser nulo.");
        if (carpetaSesionActual == null) throw new ExportacionException("No hay una sesión de video iniciada.");
        BufferedImage imagen = frame.getImagen();
        try {
            if (proceso == null) iniciarFfmpeg(imagen.getWidth(), imagen.getHeight());
            if (imagen.getWidth() != ancho || imagen.getHeight() != alto)
                throw new ExportacionException("La resolución de la captura cambió durante la grabación.");
            if (instanteInicioNanos < 0) instanteInicioNanos = frame.getTimestampMonotonoNanos();
            long transcurrido = Math.max(0L, frame.getTimestampMonotonoNanos() - instanteInicioNanos);
            long indiceObjetivo = (transcurrido * fpsObjetivo) / 1_000_000_000L;
            // Si la captura/compresión se retrasó, conserva la línea de tiempo con duplicados.
            while (framesEscritos < indiceObjetivo && ultimoFrame != null) {
                escribirBgr(ultimoFrame, entradaVideo);
                framesEscritos++;
            }
            escribirBgr(imagen, entradaVideo);
            framesEscritos++;
            ultimoFrame = imagen;
        } catch (IOException e) {
            throw new ExportacionException("No se pudo enviar el frame a FFmpeg: " + detalleError(e), e);
        }
    }

    private void iniciarFfmpeg(int w, int h) throws IOException {
        if ((w & 1) != 0 || (h & 1) != 0) throw new IOException("La resolución debe tener dimensiones pares para H.264: " + w + "x" + h);
        ancho = w; alto = h;
        ProcessBuilder pb = new ProcessBuilder(rutaEjecutableFfmpeg, "-hide_banner", "-loglevel", "error", "-y",
                "-f", "rawvideo", "-pixel_format", "bgr24", "-video_size", w + "x" + h,
                "-framerate", String.valueOf(fpsObjetivo), "-i", "pipe:0", "-an",
                "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p",
                "-movflags", "+faststart", archivoVideoSalida.toAbsolutePath().toString());
        proceso = pb.start();
        entradaVideo = new BufferedOutputStream(proceso.getOutputStream(), Math.max(65536, w * 3));
        InputStream stderr = proceso.getErrorStream();
        lectorErrores = new Thread(() -> {
            try (stderr) { byte[] b = new byte[2048]; int n; while ((n = stderr.read(b)) != -1) synchronized (salidaErrores) { salidaErrores.append(new String(b, 0, n, java.nio.charset.StandardCharsets.UTF_8)); } }
            catch (IOException ignored) { }
        }, "ffmpeg-stderr");
        lectorErrores.setDaemon(true); lectorErrores.start();
    }

    private void escribirBgr(BufferedImage origen, OutputStream salida) throws IOException {
        BufferedImage bgr = origen;
        if (origen.getType() != BufferedImage.TYPE_3BYTE_BGR) {
            bgr = new BufferedImage(ancho, alto, BufferedImage.TYPE_3BYTE_BGR);
            Graphics2D g = bgr.createGraphics();
            try { g.drawImage(origen, 0, 0, null); } finally { g.dispose(); }
        }
        byte[] datos = ((java.awt.image.DataBufferByte) bgr.getRaster().getDataBuffer()).getData();
        int stride = ((java.awt.image.DataBufferByte) bgr.getRaster().getDataBuffer()).getSize() / alto;
        if (stride == ancho * 3) salida.write(datos, 0, ancho * alto * 3);
        else for (int y = 0; y < alto; y++) salida.write(datos, y * stride, ancho * 3);
        salida.flush();
    }

    @Override public synchronized void finalizarSesion() throws ExportacionException {
        if (carpetaSesionActual == null) return;
        try {
            if (proceso == null) throw new ExportacionException("No se capturó ningún frame para generar el video.");
            long transcurrido = Math.max(0L, System.nanoTime() - instanteInicioNanos);
            long indiceFinObjetivo = (transcurrido * fpsObjetivo) / 1_000_000_000L;
            while (framesEscritos <= indiceFinObjetivo && ultimoFrame != null) {
                escribirBgr(ultimoFrame, entradaVideo);
                framesEscritos++;
            }
            entradaVideo.close();
            int codigo = proceso.waitFor();
            if (lectorErrores != null) lectorErrores.join(2000);
            if (codigo != 0) throw new ExportacionException("FFmpeg finalizó con código " + codigo + ". " + detalleError(null));
        } catch (IOException e) {
            throw new ExportacionException("No se pudo cerrar la entrada de FFmpeg.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (proceso != null) proceso.destroyForcibly();
            throw new ExportacionException("Se interrumpió la finalización del video.", e);
        } finally {
            proceso = null; entradaVideo = null; lectorErrores = null; ancho = -1; alto = -1;
            instanteInicioNanos = -1L; framesEscritos = 0; ultimoFrame = null; carpetaSesionActual = null;
        }
    }

    private String detalleError(Exception e) {
        synchronized (salidaErrores) {
            return salidaErrores.length() == 0 ? (e == null ? "Sin detalle adicional." : e.getMessage()) : salidaErrores.toString();
        }
    }

    public Path getArchivoVideoSalida() { return archivoVideoSalida; }
    public Path getCarpetaSesionActual() { return carpetaSesionActual; }
}
