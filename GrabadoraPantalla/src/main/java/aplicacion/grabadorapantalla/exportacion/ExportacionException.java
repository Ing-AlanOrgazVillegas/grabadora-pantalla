package aplicacion.grabadorapantalla.exportacion;

/**
 *
 * @author Alan
 */
public class ExportacionException extends Exception {

    public ExportacionException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }

    public ExportacionException(String mensaje) {
        super(mensaje);
    }
}
