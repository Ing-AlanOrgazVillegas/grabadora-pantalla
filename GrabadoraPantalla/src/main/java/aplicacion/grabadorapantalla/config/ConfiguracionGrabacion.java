/*
 * FPS, area, carpeta de salida, formato
 */
package aplicacion.grabadorapantalla.config;

import java.awt.Rectangle;
import java.awt.Toolkit;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;

/**
 *
 * @author Alan
 */
public class ConfiguracionGrabacion {
    
    public static final int FPS_POR_DEFECTO = 30;
    public static final int FPS_MINIMO = 1;
    public static final int FPS_MAXIMO = 60;
    
    private final Path carpetaSalida;
    private final int fps;
    private final Rectangle areaCaptura;
    
    public ConfiguracionGrabacion(Path carpetaSalida, int fps, Rectangle areaCaptura) {
        this.carpetaSalida = Objects.requireNonNull(carpetaSalida, "La carpeta de salida no puede ser nula.");
        if (fps < FPS_MINIMO || fps > FPS_MAXIMO) {
            throw new IllegalArgumentException(
                    "Los FPS deben estar entre " + FPS_MINIMO + " y " + FPS_MAXIMO + "."
            );
        }
        this.areaCaptura = validarArea(areaCaptura);
        this.fps = fps;
    }
    
    public static ConfiguracionGrabacion porDefecto() {
        Path carpetaDefecto = Paths.get(System.getProperty("user.home"), "Videos", "GrabadoraPantalla");
        Rectangle pantallaCompleta = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        return new ConfiguracionGrabacion(carpetaDefecto, FPS_POR_DEFECTO, pantallaCompleta);
    }
    
    private Rectangle validarArea(Rectangle area) {
        Rectangle objetivo = (area != null) ? area : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        if (objetivo.width <= 0 || objetivo.height <= 0) {
            throw new IllegalArgumentException("El área de captura debe tener ancho y alto mayores a 0.");
        }
        return new Rectangle(objetivo);
    }
    
    public Path getCarpetaSalida() {
        return carpetaSalida;
    }

    public int getFps() {
        return fps;
    }

    public Rectangle getAreaCaptura() {
        return new Rectangle(areaCaptura);
    }

    public long calcularIntervaloMillis() {
        return Math.max(1L, 1000L / fps);
    }
}
