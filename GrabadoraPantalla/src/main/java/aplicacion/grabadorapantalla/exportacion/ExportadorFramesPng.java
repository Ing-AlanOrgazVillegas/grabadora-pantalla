/*
 * Primera implementación sencilla en disco
 */
package aplicacion.grabadorapantalla.exportacion;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import javax.imageio.ImageIO;

/**
 *
 * @author Alan
 */
public class ExportadorFramesPng implements ExportadorGrabacion{
    
    private static final DateTimeFormatter FORMATO_SESION = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    
    private Path carpetaSesionActual;
    
    @Override
    public void iniciarSesion(Path carpetaBase) throws ExportacionException {
        Objects.requireNonNull(carpetaBase, "La carpeta base de salida no puede ser nula.");
        String nombreSesion = "sesion_" + LocalDateTime.now().format(FORMATO_SESION);
        Path destino = carpetaBase.resolve(nombreSesion);

        try {
            Files.createDirectories(destino);
            this.carpetaSesionActual = destino;
        } catch (IOException e) {
            throw new ExportacionException("No se pudo crear la carpeta de sesión: " + destino, e);
        }
    }
    
    @Override
    public void exportarFrame(FrameCapturado frame) throws ExportacionException {
        Objects.requireNonNull(frame, "El frame a exportar no puede ser nulo.");
        if (carpetaSesionActual == null) {
            throw new ExportacionException("No hay una sesión de exportación activa.");
        }

        String nombreArchivo = String.format("frame_%06d.png", frame.getNumeroFrame());
        Path archivoDestino = carpetaSesionActual.resolve(nombreArchivo);

        try {
            boolean escrito = ImageIO.write(frame.getImagen(), "png", archivoDestino.toFile());
            if (!escrito) {
                throw new ExportacionException("No se encontró un escritor de imagen PNG compatible.");
            }
        } catch (IOException e) {
            throw new ExportacionException("Error al guardar el archivo: " + archivoDestino, e);
        }
    }

    @Override
    public void finalizarSesion() {
        // En exportación a PNG por frame no queda stream abierto que cerrar;
        // se limpia la referencia de la sesión actual.
        this.carpetaSesionActual = null;
    }

    public Path getCarpetaSesionActual() {
        return carpetaSesionActual;
    }
}
