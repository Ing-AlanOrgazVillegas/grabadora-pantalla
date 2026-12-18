/*
 * Interfaz de captura (pantalla completa/región)
 */
package aplicacion.grabadorapantalla.captura;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.awt.Rectangle;

/**
 *
 * @author Alan
 */
public interface CapturadorPantalla {

    FrameCapturado capturar(int numeroFrame, Rectangle areaCaptura) throws CapturaException;
}
