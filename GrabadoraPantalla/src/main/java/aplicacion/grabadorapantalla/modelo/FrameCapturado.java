/*
 * imagen + timestamp / indice de frame
 */
package aplicacion.grabadorapantalla.modelo;

import java.awt.image.BufferedImage;
import java.time.Instant;

/**
 *
 * @author Alan
 */
public class FrameCapturado {
    
    private final int numeroFrame;
    private final Instant timestamp;
    private final long timestampMonotonoNanos;
    private final BufferedImage imagen;
    
    public FrameCapturado(int numeroFrame, Instant timestamp, BufferedImage imagen) {
        this(numeroFrame, timestamp, System.nanoTime(), imagen);
    }

    public FrameCapturado(int numeroFrame, Instant timestamp, long timestampMonotonoNanos, BufferedImage imagen) {
        if (numeroFrame < 1) {
            throw new IllegalArgumentException("El número de frame debe ser mayor o igual a 1.");
        }
        if (timestamp == null) {
            throw new IllegalArgumentException("El timestamp no puede ser nulo.");
        }
        if (imagen == null) {
            throw new IllegalArgumentException("La imagen capturada no puede ser nula.");
        }
        this.numeroFrame = numeroFrame;
        this.timestamp = timestamp;
        this.timestampMonotonoNanos = timestampMonotonoNanos;
        this.imagen = imagen;
    }
    
    public int getNumeroFrame() {
        return numeroFrame;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public long getTimestampMonotonoNanos() {
        return timestampMonotonoNanos;
    }

    public BufferedImage getImagen() {
        return imagen;
    }
}
