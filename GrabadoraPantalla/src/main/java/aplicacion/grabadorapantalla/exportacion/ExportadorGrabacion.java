/*
 * Interfaz (frames PNG, video MP4/AVI, etc.)
 */
package aplicacion.grabadorapantalla.exportacion;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.nio.file.Path;

/**
 *
 * @author Alan
 */
public interface ExportadorGrabacion extends AutoCloseable {

    void iniciarSesion(Path carpetaBase) throws ExportacionException;

    void exportarFrame(FrameCapturado frame) throws ExportacionException;

    void finalizarSesion() throws ExportacionException;

    @Override
    default void close() throws ExportacionException {
        finalizarSesion();
    }
}
