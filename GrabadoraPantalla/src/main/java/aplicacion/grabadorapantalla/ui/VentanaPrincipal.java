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
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

public class VentanaPrincipal extends JFrame implements GrabadoraServicio.OyenteGrabacion {

    private enum FormatoSalida {
        VIDEO_MP4("Video (.mp4 - FFmpeg)"),
        FRAMES_PNG("Frames (.png)");

        private final String etiqueta;

        FormatoSalida(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    private final GrabadoraServicio servicio;

    private JTextField txtCarpetaSalida;
    private JButton btnExplorar;
    private JSpinner spinnerFps;
    private JComboBox<FormatoSalida> comboFormato;
    private JButton btnIniciar;
    private JButton btnDetener;
    private JLabel lblEstado;
    private JLabel lblFrames;
    private JTextArea txtLog;

    private ExportadorGrabacion ultimoExportadorUsado;

    public VentanaPrincipal() {
        super("Grabadora de Pantalla");
        ConfiguracionGrabacion configInicial = ConfiguracionGrabacion.porDefecto();

        GrabadoraServicio servicioCreado = null;
        try {
            CapturadorPantalla capturador = new CapturadorRobot();
            GrabadoraServicio.FabricaExportador fabrica = config -> {
                FormatoSalida formato = obtenerFormatoSeleccionado();
                ExportadorGrabacion exportador = (formato == FormatoSalida.FRAMES_PNG)
                        ? new ExportadorFramesPng()
                        : new ExportadorVideoFfmpeg(config.getFps());
                this.ultimoExportadorUsado = exportador;
                return exportador;
            };
            servicioCreado = new GrabadoraServicio(capturador, fabrica, this);
        } catch (CapturaException e) {
            JOptionPane.showMessageDialog(
                    this,
                    "No se pudo inicializar el capturador de pantalla: " + e.getMessage(),
                    "Error de inicialización",
                    JOptionPane.ERROR_MESSAGE
            );
        }
        this.servicio = servicioCreado;

        inicializarComponentes(configInicial);
        configurarEventos();
        actualizarEstadoControles(EstadoGrabacion.LISTO);
    }

    private FormatoSalida obtenerFormatoSeleccionado() {
        if (comboFormato == null || comboFormato.getSelectedItem() == null) {
            return FormatoSalida.VIDEO_MP4;
        }
        return (FormatoSalida) comboFormato.getSelectedItem();
    }

    private void inicializarComponentes(ConfiguracionGrabacion configInicial) {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(580, 380));
        setLocationRelativeTo(null);

        JPanel panelPrincipal = new JPanel(new BorderLayout(10, 10));
        panelPrincipal.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Panel superior: configuración
        JPanel panelConfig = new JPanel(new GridBagLayout());
        panelConfig.setBorder(BorderFactory.createTitledBorder("Configuración"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        panelConfig.add(new JLabel("Carpeta salida:"), gbc);

        txtCarpetaSalida = new JTextField(configInicial.getCarpetaSalida().toString());
        gbc.gridx = 1;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        panelConfig.add(txtCarpetaSalida, gbc);

        btnExplorar = new JButton("Explorar...");
        gbc.gridx = 2;
        gbc.gridy = 0;
        gbc.weightx = 0;
        panelConfig.add(btnExplorar, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        panelConfig.add(new JLabel("FPS:"), gbc);

        SpinnerNumberModel modeloFps = new SpinnerNumberModel(
                configInicial.getFps(),
                ConfiguracionGrabacion.FPS_MINIMO,
                30,
                1
        );
        spinnerFps = new JSpinner(modeloFps);
        gbc.gridx = 1;
        gbc.gridy = 1;
        gbc.weightx = 0;
        panelConfig.add(spinnerFps, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        panelConfig.add(new JLabel("Formato:"), gbc);

        comboFormato = new JComboBox<>(FormatoSalida.values());
        comboFormato.setSelectedItem(FormatoSalida.VIDEO_MP4);
        gbc.gridx = 1;
        gbc.gridy = 2;
        gbc.weightx = 0;
        panelConfig.add(comboFormato, gbc);

        // Panel central: estado y log
        JPanel panelCentro = new JPanel(new BorderLayout(6, 6));
        panelCentro.setBorder(BorderFactory.createTitledBorder("Estado de la sesión"));

        JPanel panelMetricas = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        lblEstado = new JLabel("Estado: LISTO");
        lblFrames = new JLabel("Frames capturados: 0");
        panelMetricas.add(lblEstado);
        panelMetricas.add(lblFrames);

        txtLog = new JTextArea(7, 42);
        txtLog.setEditable(false);
        JScrollPane scrollLog = new JScrollPane(txtLog);

        panelCentro.add(panelMetricas, BorderLayout.NORTH);
        panelCentro.add(scrollLog, BorderLayout.CENTER);

        // Panel inferior: botones de acción
        JPanel panelAcciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        btnIniciar = new JButton("Iniciar grabación");
        btnDetener = new JButton("Detener");
        panelAcciones.add(btnIniciar);
        panelAcciones.add(btnDetener);

        panelPrincipal.add(panelConfig, BorderLayout.NORTH);
        panelPrincipal.add(panelCentro, BorderLayout.CENTER);
        panelPrincipal.add(panelAcciones, BorderLayout.SOUTH);

        setContentPane(panelPrincipal);
        pack();
    }

    private void configurarEventos() {
        btnExplorar.addActionListener(e -> seleccionarCarpeta());
        btnIniciar.addActionListener(e -> iniciarGrabacion());
        btnDetener.addActionListener(e -> detenerGrabacion());

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (servicio != null && servicio.getEstadoActual() == EstadoGrabacion.GRABANDO) {
                    servicio.detener();
                }
                dispose();
            }
        });
    }

    private void seleccionarCarpeta() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        String rutaActual = txtCarpetaSalida.getText().trim();
        if (!rutaActual.isEmpty()) {
            chooser.setCurrentDirectory(Paths.get(rutaActual).toFile());
        }

        int resultado = chooser.showOpenDialog(this);
        if (resultado == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            txtCarpetaSalida.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void iniciarGrabacion() {
        if (servicio == null) {
            JOptionPane.showMessageDialog(
                    this,
                    "El servicio de grabación no está disponible.",
                    "Error",
                    JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        String textoRuta = txtCarpetaSalida.getText().trim();
        if (textoRuta.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this,
                    "Selecciona o escribe una carpeta de salida válida.",
                    "Dato requerido",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        int fps = (Integer) spinnerFps.getValue();
        Rectangle pantallaCompleta = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        ConfiguracionGrabacion config = new ConfiguracionGrabacion(
                Paths.get(textoRuta),
                fps,
                pantallaCompleta
        );

        lblFrames.setText("Frames capturados: 0");
        agregarLog("Iniciando grabación (" + obtenerFormatoSeleccionado() + ") a " + fps + " FPS...");
        servicio.iniciar(config);
    }

    private void detenerGrabacion() {
        if (servicio != null) {
            agregarLog("Deteniendo grabación y procesando salida...");
            servicio.detener();
        }
    }

    private void actualizarEstadoControles(EstadoGrabacion estado) {
        boolean grabando = (estado == EstadoGrabacion.GRABANDO);
        boolean deteniendo = (estado == EstadoGrabacion.DETENIENDO);

        btnIniciar.setEnabled(!grabando && !deteniendo && servicio != null);
        btnDetener.setEnabled(grabando);
        btnExplorar.setEnabled(!grabando && !deteniendo);
        txtCarpetaSalida.setEnabled(!grabando && !deteniendo);
        spinnerFps.setEnabled(!grabando && !deteniendo);
        comboFormato.setEnabled(!grabando && !deteniendo);
        lblEstado.setText("Estado: " + estado.name());
    }

    private void agregarLog(String mensaje) {
        txtLog.append(mensaje + "\n");
        txtLog.setCaretPosition(txtLog.getDocument().getLength());
    }

    @Override
    public void alCambiarEstado(EstadoGrabacion nuevoEstado) {
        SwingUtilities.invokeLater(() -> {
            actualizarEstadoControles(nuevoEstado);
            if (nuevoEstado == EstadoGrabacion.DETENIENDO && obtenerFormatoSeleccionado() == FormatoSalida.VIDEO_MP4) {
                agregarLog("Codificando video con FFmpeg...");
            } else if (nuevoEstado == EstadoGrabacion.LISTO) {
                mostrarResultadoSesion();
            }
        });
    }

    private void mostrarResultadoSesion() {
        if (ultimoExportadorUsado instanceof ExportadorVideoFfmpeg) {
            ExportadorVideoFfmpeg expVideo = (ExportadorVideoFfmpeg) ultimoExportadorUsado;
            Path video = expVideo.getArchivoVideoSalida();
            if (video != null && video.toFile().exists()) {
                agregarLog("Video generado en: " + video);
                return;
            }
        } else if (ultimoExportadorUsado instanceof ExportadorFramesPng) {
            ExportadorFramesPng expPng = (ExportadorFramesPng) ultimoExportadorUsado;
            Path carpeta = expPng.getCarpetaSesionActual();
            if (carpeta != null) {
                agregarLog("Frames guardados en: " + carpeta);
                return;
            }
        }
        agregarLog("Listo.");
    }

    @Override
    public void alCapturarFrame(int totalFrames) {
        SwingUtilities.invokeLater(() -> lblFrames.setText("Frames capturados: " + totalFrames));
    }

    @Override
    public void alOcurrirError(String mensaje, Throwable causa) {
        SwingUtilities.invokeLater(() -> {
            agregarLog("ERROR: " + mensaje);
            JOptionPane.showMessageDialog(
                    this,
                    mensaje + (causa != null && causa.getMessage() != null ? "\n" + causa.getMessage() : ""),
                    "Error de grabación",
                    JOptionPane.ERROR_MESSAGE
            );
        });
    }
}