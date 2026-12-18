package aplicacion.grabadorapantalla.captura;

/**
 *
 * @author Alan
 */
public class CapturaException extends Exception {
    
    public CapturaException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
    
    public CapturaException(String mensaje) {
        super(mensaje);
    }
}
