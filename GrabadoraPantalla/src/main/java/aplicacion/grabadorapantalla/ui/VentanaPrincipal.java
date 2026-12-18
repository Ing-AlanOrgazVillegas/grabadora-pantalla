package aplicacion.grabadorapantalla.ui;

import aplicacion.grabadorapantalla.captura.CapturadorPantalla;
import aplicacion.grabadorapantalla.captura.CapturadorRobot;
import aplicacion.grabadorapantalla.captura.CapturaException;
import aplicacion.grabadorapantalla.config.ConfiguracionGrabacion;
import aplicacion.grabadorapantalla.exportacion.ExportadorFramesPng;
import aplicacion.grabadorapantalla.exportacion.ExportadorGrabacion;
import aplicacion.grabadorapantalla.exportacion.ExportadorVideoFfmpeg;
import aplicacion.grabadorapantalla.modelo.EstadoGrabacion;
import aplicacion.grabadorapantalla.servicio.GrabadoraServicio;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Ventana principal con una acción directa y ajustes secundarios. */
public class VentanaPrincipal extends JFrame implements GrabadoraServicio.OyenteGrabacion {

    private enum FormatoSalida {
        VIDEO_MP4("Video MP4 (recomendado)"), FRAMES_PNG("Imágenes PNG");
        private final String etiqueta;
        FormatoSalida(String etiqueta) { this.etiqueta = etiqueta; }
        @Override public String toString() { return etiqueta; }
    }

    private static final Color FONDO = new Color(244, 247, 251);
    private static final Color AZUL = new Color(37, 99, 235);
    private static final Color ROJO = new Color(220, 38, 38);
    private static final Color TEXTO = new Color(31, 41, 55);
    private final GrabadoraServicio servicio;
    private JTextField txtCarpetaSalida;
    private JButton btnExplorar, btnGrabar, btnOpciones;
    private JSpinner spinnerFps;
    private JComboBox<FormatoSalida> comboFormato;
    private JLabel lblEstado, lblIndicador, lblTiempo, lblFrames, lblDestino;
    private JTextArea txtLog;
    private JPanel panelOpciones;
    private ExportadorGrabacion ultimoExportadorUsado;
    private Instant inicioSesion;
    private final Timer timerDuracion;
    private volatile boolean cerrando;

    public VentanaPrincipal() {
        super("Grabadora de pantalla");
        ConfiguracionGrabacion configInicial = ConfiguracionGrabacion.porDefecto();
        GrabadoraServicio creado = null;
        try {
            CapturadorPantalla capturador = new CapturadorRobot();
            creado = new GrabadoraServicio(capturador, config -> {
                ExportadorGrabacion exp = obtenerFormatoSeleccionado() == FormatoSalida.FRAMES_PNG
                        ? new ExportadorFramesPng() : new ExportadorVideoFfmpeg(config.getFps());
                ultimoExportadorUsado = exp;
                return exp;
            }, this);
        } catch (CapturaException e) {
            JOptionPane.showMessageDialog(this, "No se pudo preparar la captura de pantalla.\n" + e.getMessage(),
                    "No se pudo iniciar", JOptionPane.ERROR_MESSAGE);
        }
        servicio = creado;
        timerDuracion = new Timer(500, e -> actualizarTiempo());
        inicializarComponentes(configInicial);
        configurarEventos();
        actualizarEstadoControles(EstadoGrabacion.LISTO);
    }

    private FormatoSalida obtenerFormatoSeleccionado() {
        return comboFormato == null || comboFormato.getSelectedItem() == null
                ? FormatoSalida.VIDEO_MP4 : (FormatoSalida) comboFormato.getSelectedItem();
    }

    private void inicializarComponentes(ConfiguracionGrabacion config) {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(600, 480));
        setPreferredSize(new Dimension(700, 570));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 18));
        root.setBackground(FONDO);
        root.setBorder(BorderFactory.createEmptyBorder(26, 32, 26, 32));

        JPanel encabezado = new JPanel(new BorderLayout(0, 5));
        encabezado.setOpaque(false);
        JLabel titulo = new JLabel("Grabadora de pantalla");
        titulo.setFont(new Font("Segoe UI", Font.BOLD, 25)); titulo.setForeground(TEXTO);
        JLabel subtitulo = new JLabel("Graba lo que ocurre en tu pantalla con un solo botón.");
        subtitulo.setFont(new Font("Segoe UI", Font.PLAIN, 14)); subtitulo.setForeground(new Color(100, 116, 139));
        encabezado.add(titulo, BorderLayout.NORTH); encabezado.add(subtitulo, BorderLayout.CENTER);

        JPanel centro = new JPanel(new BorderLayout(0, 16)); centro.setOpaque(false);
        JPanel tarjeta = new JPanel(new GridBagLayout()); tarjeta.setBackground(Color.WHITE);
        tarjeta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240)),
                BorderFactory.createEmptyBorder(24, 24, 24, 24)));
        GridBagConstraints c = new GridBagConstraints(); c.gridx = 0; c.gridy = 0; c.insets = new Insets(5, 8, 5, 8);
        lblIndicador = new JLabel("●"); lblIndicador.setForeground(new Color(100, 116, 139));
        lblIndicador.setFont(new Font("Segoe UI", Font.BOLD, 18));
        lblEstado = new JLabel("Listo para grabar"); lblEstado.setFont(new Font("Segoe UI", Font.BOLD, 20)); lblEstado.setForeground(TEXTO);
        JPanel estado = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0)); estado.setOpaque(false);
        estado.add(lblIndicador); estado.add(lblEstado); tarjeta.add(estado, c);

        c.gridy++; c.insets = new Insets(12, 8, 4, 8);
        lblTiempo = new JLabel("00:00:00"); lblTiempo.setHorizontalAlignment(SwingConstants.CENTER);
        lblTiempo.setFont(new Font("Segoe UI", Font.BOLD, 42)); lblTiempo.setForeground(TEXTO); tarjeta.add(lblTiempo, c);
        c.gridy++; c.insets = new Insets(2, 8, 12, 8);
        lblFrames = new JLabel("La grabación se guardará como video MP4");
        lblFrames.setFont(new Font("Segoe UI", Font.PLAIN, 13)); lblFrames.setForeground(new Color(100, 116, 139)); tarjeta.add(lblFrames, c);

        btnGrabar = new JButton("●   Empezar a grabar");
        btnGrabar.setFont(new Font("Segoe UI", Font.BOLD, 17)); btnGrabar.setForeground(Color.WHITE);
        btnGrabar.setBackground(AZUL); btnGrabar.setOpaque(true); btnGrabar.setFocusPainted(false);
        btnGrabar.setBorderPainted(false); btnGrabar.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        btnGrabar.setPreferredSize(new Dimension(290, 58));
        JPanel accion = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0)); accion.setOpaque(false); accion.add(btnGrabar);
        centro.add(tarjeta, BorderLayout.CENTER); centro.add(accion, BorderLayout.SOUTH);

        JPanel inferior = new JPanel(new BorderLayout(0, 10)); inferior.setOpaque(false);
        JPanel destinoPanel = new JPanel(new BorderLayout(8, 0)); destinoPanel.setOpaque(false);
        lblDestino = new JLabel("Se guardará en: " + config.getCarpetaSalida());
        lblDestino.setFont(new Font("Segoe UI", Font.PLAIN, 12)); lblDestino.setForeground(new Color(71, 85, 105));
        btnOpciones = new JButton("Opciones ▾"); estiloSecundario(btnOpciones);
        JPanel controlesInferiores = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); controlesInferiores.setOpaque(false); controlesInferiores.add(btnOpciones);
        destinoPanel.add(lblDestino, BorderLayout.CENTER); destinoPanel.add(controlesInferiores, BorderLayout.EAST);

        panelOpciones = crearPanelOpciones(config);
        panelOpciones.setVisible(false);
        txtLog = new JTextArea(3, 40); txtLog.setEditable(false); txtLog.setLineWrap(true); txtLog.setWrapStyleWord(true);
        txtLog.setFont(new Font("Segoe UI", Font.PLAIN, 12)); txtLog.setForeground(new Color(71, 85, 105)); txtLog.setBackground(FONDO);
        txtLog.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        inferior.add(destinoPanel, BorderLayout.NORTH); inferior.add(panelOpciones, BorderLayout.CENTER); inferior.add(txtLog, BorderLayout.SOUTH);

        root.add(encabezado, BorderLayout.NORTH); root.add(centro, BorderLayout.CENTER); root.add(inferior, BorderLayout.SOUTH);
        setContentPane(root); pack(); setLocationRelativeTo(null);
    }

    private JPanel crearPanelOpciones(ConfiguracionGrabacion config) {
        JPanel panel = new JPanel(new GridBagLayout()); panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        GridBagConstraints c = new GridBagConstraints(); c.insets = new Insets(5, 5, 5, 8); c.anchor = GridBagConstraints.WEST;
        c.gridx = 0; c.gridy = 0; panel.add(new JLabel("Carpeta:"), c);
        txtCarpetaSalida = new JTextField(config.getCarpetaSalida().toString(), 24); c.gridx = 1; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; panel.add(txtCarpetaSalida, c);
        txtCarpetaSalida.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { actualizarDestino(); }
            @Override public void removeUpdate(DocumentEvent e) { actualizarDestino(); }
            @Override public void changedUpdate(DocumentEvent e) { actualizarDestino(); }
        });
        btnExplorar = new JButton("Elegir…"); estiloSecundario(btnExplorar); c.gridx = 2; c.weightx = 0; c.fill = GridBagConstraints.NONE; panel.add(btnExplorar, c);
        c.gridx = 0; c.gridy = 1; panel.add(new JLabel("Calidad:"), c);
        spinnerFps = new JSpinner(new SpinnerNumberModel(config.getFps(), ConfiguracionGrabacion.FPS_MINIMO, 30, 1)); c.gridx = 1; panel.add(spinnerFps, c);
        JLabel ayudaFps = new JLabel("FPS (30 recomendado)"); ayudaFps.setForeground(new Color(100, 116, 139)); c.gridx = 2; panel.add(ayudaFps, c);
        c.gridx = 0; c.gridy = 2; panel.add(new JLabel("Guardar como:"), c);
        comboFormato = new JComboBox<>(FormatoSalida.values()); comboFormato.setSelectedItem(FormatoSalida.VIDEO_MP4); c.gridx = 1; c.gridwidth = 2; panel.add(comboFormato, c);
        return panel;
    }

    private void estiloSecundario(JButton boton) {
        boton.setFont(new Font("Segoe UI", Font.PLAIN, 12)); boton.setFocusPainted(false);
    }

    private void configurarEventos() {
        btnExplorar.addActionListener(e -> seleccionarCarpeta());
        btnGrabar.addActionListener(e -> {
            if (servicio != null && servicio.getEstadoActual() == EstadoGrabacion.GRABANDO) detenerGrabacion();
            else iniciarGrabacion();
        });
        btnOpciones.addActionListener(e -> {
            boolean visible = !panelOpciones.isVisible(); panelOpciones.setVisible(visible);
            btnOpciones.setText(visible ? "Ocultar opciones ▴" : "Opciones ▾"); pack();
        });
        comboFormato.addActionListener(e -> actualizarTextoFormato());
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (servicio != null && servicio.getEstadoActual() == EstadoGrabacion.GRABANDO) {
                    cerrarDespuesDeDetener(); return;
                }
                if (servicio != null && servicio.getEstadoActual() == EstadoGrabacion.DETENIENDO) {
                    cerrarAlTerminar = true; return;
                }
                dispose();
            }
        });
    }

    private volatile boolean cerrarAlTerminar;

    private void cerrarDespuesDeDetener() {
        cerrarAlTerminar = true; btnGrabar.setEnabled(false);
        new Thread(servicio::detener, "finalizar-grabacion").start();
    }

    private void seleccionarCarpeta() {
        JFileChooser chooser = new JFileChooser(); chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        String ruta = txtCarpetaSalida.getText().trim();
        if (!ruta.isEmpty()) chooser.setCurrentDirectory(Paths.get(ruta).toFile());
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            txtCarpetaSalida.setText(chooser.getSelectedFile().getAbsolutePath()); actualizarDestino();
        }
    }

    private void iniciarGrabacion() {
        if (servicio == null) { JOptionPane.showMessageDialog(this, "La captura de pantalla no está disponible.", "Error", JOptionPane.ERROR_MESSAGE); return; }
        String ruta = txtCarpetaSalida.getText().trim();
        if (ruta.isEmpty()) { JOptionPane.showMessageDialog(this, "Elige una carpeta para guardar la grabación.", "Falta la carpeta", JOptionPane.WARNING_MESSAGE); panelOpciones.setVisible(true); return; }
        try {
            int fps = (Integer) spinnerFps.getValue();
            ConfiguracionGrabacion config = new ConfiguracionGrabacion(Paths.get(ruta), fps,
                    new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()));
            lblTiempo.setText("00:00:00"); lblFrames.setText("Preparando la grabación…");
            agregarLog("Preparando grabación de pantalla…"); servicio.iniciar(config);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, "Revisa la carpeta y las opciones de grabación.\n" + e.getMessage(), "No se pudo iniciar", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void detenerGrabacion() {
        if (servicio == null) return;
        agregarLog("Finalizando y guardando el video…"); btnGrabar.setEnabled(false);
        new Thread(servicio::detener, "finalizar-grabacion").start();
    }

    private void actualizarEstadoControles(EstadoGrabacion estado) {
        boolean grabando = estado == EstadoGrabacion.GRABANDO;
        boolean deteniendo = estado == EstadoGrabacion.DETENIENDO;
        btnGrabar.setEnabled(!deteniendo && servicio != null);
        btnGrabar.setText(grabando ? "■   Detener y guardar" : deteniendo ? "Guardando grabación…" : "●   Empezar a grabar");
        btnGrabar.setBackground(grabando ? ROJO : AZUL);
        lblIndicador.setForeground(grabando ? ROJO : deteniendo ? new Color(245, 158, 11) : new Color(34, 197, 94));
        lblEstado.setText(grabando ? "Grabando pantalla" : deteniendo ? "Guardando tu grabación" : "Listo para grabar");
        btnOpciones.setEnabled(!grabando && !deteniendo); btnExplorar.setEnabled(!grabando && !deteniendo);
        txtCarpetaSalida.setEnabled(!grabando && !deteniendo); spinnerFps.setEnabled(!grabando && !deteniendo); comboFormato.setEnabled(!grabando && !deteniendo);
        if (grabando) { inicioSesion = Instant.now(); timerDuracion.start(); }
        if (estado == EstadoGrabacion.LISTO) {
            timerDuracion.stop();
            if (inicioSesion != null) lblTiempo.setText(formatear(Duration.between(inicioSesion, Instant.now()).getSeconds()));
        }
        if (cerrarAlTerminar && estado == EstadoGrabacion.LISTO) { dispose(); return; }
        if (estado == EstadoGrabacion.LISTO) mostrarResultadoSesion();
        actualizarTextoFormato();
    }

    private void actualizarTiempo() {
        if (inicioSesion != null) lblTiempo.setText(formatear(Duration.between(inicioSesion, Instant.now()).getSeconds()));
    }

    private String formatear(long segundos) {
        long h = segundos / 3600, m = (segundos % 3600) / 60, s = segundos % 60;
        return String.format("%02d:%02d:%02d", h, m, s);
    }

    private void actualizarDestino() {
        if (lblDestino != null && txtCarpetaSalida != null) lblDestino.setText("Se guardará en: " + txtCarpetaSalida.getText().trim());
    }

    private void actualizarTextoFormato() {
        if (lblFrames != null && servicio != null && servicio.getEstadoActual() != EstadoGrabacion.GRABANDO
                && servicio.getEstadoActual() != EstadoGrabacion.DETENIENDO) {
            lblFrames.setText(obtenerFormatoSeleccionado() == FormatoSalida.VIDEO_MP4
                    ? "La grabación se guardará como video MP4" : "Se guardarán imágenes individuales PNG");
        }
    }

    private void agregarLog(String mensaje) {
        txtLog.append(mensaje + "\n"); txtLog.setCaretPosition(txtLog.getDocument().getLength());
    }

    private void mostrarResultadoSesion() {
        if (ultimoExportadorUsado instanceof ExportadorVideoFfmpeg exp && exp.getArchivoVideoSalida() != null
                && exp.getArchivoVideoSalida().toFile().exists()) {
            agregarLog("Video guardado: " + exp.getArchivoVideoSalida());
            lblFrames.setText("Video guardado correctamente");
        } else if (ultimoExportadorUsado instanceof ExportadorFramesPng exp && exp.getCarpetaSesionActual() != null) {
            agregarLog("Imágenes guardadas en: " + exp.getCarpetaSesionActual());
        } else if (inicioSesion != null) agregarLog("Grabación finalizada.");
    }

    @Override public void alCambiarEstado(EstadoGrabacion nuevoEstado) {
        SwingUtilities.invokeLater(() -> actualizarEstadoControles(nuevoEstado));
    }

    @Override public void alCapturarFrame(int totalFrames) {
        // La pantalla principal prioriza la duración; el conteo exacto queda fuera del flujo básico.
    }

    @Override public void alOcurrirError(String mensaje, Throwable causa) {
        SwingUtilities.invokeLater(() -> {
            agregarLog("No se pudo completar la grabación: " + mensaje);
            JOptionPane.showMessageDialog(this, mensaje + (causa != null && causa.getMessage() != null ? "\n" + causa.getMessage() : ""),
                    "Problema con la grabación", JOptionPane.ERROR_MESSAGE);
        });
    }
}
