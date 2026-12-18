/*
 * Implementación con java.awt.Robot
 */
package aplicacion.grabadorapantalla.captura;

import aplicacion.grabadorapantalla.modelo.FrameCapturado;
import java.awt.AWTException;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.Objects;

/**
 *
 * @author Alan
 */
public class CapturadorRobot implements CapturadorPantalla {
    
    private final Robot robot;
    
    public CapturadorRobot() throws CapturaException {
        try {
            this.robot = new Robot();
        } catch (AWTException e) {
            throw new CapturaException("No se pudo inicializar java.awt.Robot para capturar la pantalla.", e);
        }
    }

    @Override
    public FrameCapturado capturar(int numeroFrame, Rectangle areaCaptura) throws CapturaException {
        
        Objects.requireNonNull(areaCaptura, "El área de captura no puede ser nula.");
        
        if (areaCaptura.width <= 0 || areaCaptura.height <= 0) {
            throw new CapturaException("El área de captura tiene dimensiones inválidas.");
        }

        try {
            long timestampMonotono = System.nanoTime();
            BufferedImage imagen = robot.createScreenCapture(areaCaptura);
            if (imagen == null) {
                throw new CapturaException("La captura devolvió una imagen nula.");
            }
            return new FrameCapturado(numeroFrame, Instant.now(), timestampMonotono, imagen);
        } catch (SecurityException e) {
            throw new CapturaException("Permisos insuficientes para capturar la pantalla.", e);
        } catch (RuntimeException e) {
            throw new CapturaException("Error inesperado al capturar el frame #" + numeroFrame, e);
        }
    }
    
}
