/*
 * BiblioHouse - Un gestor de biblioteca personal.
 * Copyright (C) 2026 Fernando Lago Dávila
 *
 * Este programa es software libre: usted puede redistribuirlo y/o modificarlo
 * bajo los términos de la Licencia Pública General de GNU tal como se publica
 * por la Free Software Foundation, ya sea la versión 3 de la Licencia, o
 * (a su opción) cualquier versión posterior.
 *
 * Este programa se distribuye con la esperanza de que sea útil, pero
 * SIN NINGUNA GARANTÍA; sin siquiera la garantía implícita de
 * COMERCIABILIDAD o APTITUD PARA UN PROPÓSITO PARTICULAR. Vea la
 * Licencia Pública General de GNU para más detalles.
 *
 * Usted debería haber recibido una copia de la Licencia Pública General de GNU
 * junto con este programa. Si no es así, vea <https://www.gnu.org/licenses/>.
 */
package com.ferlagod.bibliohousefx;


import com.bibliohouse.logic.LanguageManager;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import com.bibliohouse.logic.EbookMetadataService;
import com.bibliohouse.logic.EstadoLectura;
import com.bibliohouse.logic.Libro;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListView;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

/**
 * Controlador para la edición de libros. Permite modificar datos como título,
 * autor, portada o gestionar las estanterías.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.4
 */
public class EditarLibroController {

    @FXML
    private TextField txtTitulo; // Campo de texto para el título del libro
    @FXML
    private TextField txtAutor; // Campo de texto para el autor
    @FXML
    private TextField txtEditorial; // Campo de texto para la editorial
    @FXML
    private TextField txtGenero; // Campo de texto para el género
    @FXML
    private TextField txtIsbn; // Campo de texto para el ISBN
    @FXML
    private TextField txtSerie;
    @FXML
    private TextField txtOrden;
    @FXML
    private TextField txtUbicacion;
    @FXML
    private Spinner<Integer> spinnerAnio; // Selector numérico para el año de publicación
    @FXML
    private ComboBox<EstadoLectura> cmbEstadoLectura; // Desplegable fuertemente tipado para el estado de lectura
    @FXML
    private ComboBox<String> cmbCalificacion; // Desplegable para seleccionar la calificación
    @FXML
    private ImageView imgPortada; // Componente para mostrar la imagen de portada
    @FXML
    private TextArea txtResena; // Campo de texto multilínea para la reseña (si aplica)
    @FXML
    private CheckBox chkPoseido; // Checkbox para indicar si se posee el libro o no
    @FXML
    private ListView<String> listaEstanterias;
    @FXML
    private ComboBox<String> cmbNuevaEstanteria;
    private Libro libro;
    private String rutaPortadaActual;
    private static final java.util.logging.Logger LOGGER = java.util.logging.Logger.getLogger(EditarLibroController.class.getName());
    private boolean guardado = false;
    private ObservableList<String> modeloEstanterias;
    private String rutaUsuario;
    @FXML
    private javafx.scene.control.Button btnBuscarPortada;
    @FXML
    private javafx.scene.control.Label lblArchivoDigital;
    @FXML
    private javafx.scene.control.Button btnDesvincular;
    private String rutaArchivoDigitalActual;
    // Portada extraída de un e-book a covers/ con un id provisional; al
    // guardar se copia con el id real y esta copia se borra (también al cancelar).
    private String portadaExtraidaTemporal;

    /**
     * Configuración inicial de la ventana. Prepara los desplegables de
     * calificación y estado, y configura el selector de año.
     */
    @FXML
    public void initialize() {
        // Inicializar ComboBox de estado de lectura y de calificación
        cmbEstadoLectura.getItems().setAll(EstadoLectura.values());
        cmbEstadoLectura.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(EstadoLectura object) {
                return object != null ? object.getEtiqueta() : "";
            }

            @Override
            public EstadoLectura fromString(String string) {
                return EstadoLectura.fromString(string);
            }
        });
        cmbCalificacion.getItems().addAll(
                LanguageManager.getString("edit.rating.none", "Sin calificar"),
                LanguageManager.getString("edit.rating.1", "★ (Malo)"),
                LanguageManager.getString("edit.rating.2", "★★ (Regular)"),
                LanguageManager.getString("edit.rating.3", "★★★ (Bueno)"),
                LanguageManager.getString("edit.rating.4", "★★★★ (Muy bueno)"),
                LanguageManager.getString("edit.rating.5", "★★★★★ (Excelente)"));

        // Configurar Spinner de año
        spinnerAnio.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 3000, 2024));

        // Inicializar lista de estanterías
        modeloEstanterias = FXCollections.observableArrayList();
        listaEstanterias.setItems(modeloEstanterias);

        // Configuración Drag & Drop para la portada 
        imgPortada.setOnDragOver(event -> {
            // Aceptamos solo si lo que arrastran es un archivo (o varios)
            if (event.getDragboard().hasFiles()) {
                event.acceptTransferModes(javafx.scene.input.TransferMode.COPY);
            }
            event.consume();
        });

        imgPortada.setOnDragDropped(event -> {
            javafx.scene.input.Dragboard db = event.getDragboard();
            boolean success = false;
            if (db.hasFiles()) {
                // Cogemos solo el primer archivo, por si sueltan varios de golpe
                File file = db.getFiles().get(0);

                // Verificamos si es un e-book
                if (EbookMetadataService.esArchivoEbook(file)) {
                    // Es un e-book: vincular el archivo y extraer portada si es posible
                    rutaArchivoDigitalActual = file.getAbsolutePath();
                    actualizarVistaArchivoDigital();

                    // Intentar extraer portada del ebook (en segundo plano: un
                    // PDF o EPUB grande bloqueaba la ventana)
                    extraerPortadaEnSegundoPlano(file);
                    success = true;
                } else {
                    // Verificamos de forma sencilla si es una imagen por la extensión
                    String nombre = file.getName().toLowerCase(java.util.Locale.ROOT);
                    boolean extensionImagen = nombre.endsWith(".jpg") || nombre.endsWith(".jpeg") || nombre.endsWith(".png") || nombre.endsWith(".gif");
                    if (extensionImagen && com.bibliohouse.utils.RutasSeguras.esImagenReal(file)) {
                        try {
                            rutaPortadaActual = file.getAbsolutePath();
                            com.bibliohouse.utils.ImageLoader.load(rutaPortadaActual, imgPortada, 300, 450);
                            success = true;
                        } catch (Exception e) {
                            mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.no_se_pudo_cargar_la_imagen", "No se pudo cargar la imagen soltada."));
                        }
                    } else {
                        mostrarAlerta(LanguageManager.getString("ui.formato_incorrecto", "Formato incorrecto"), LanguageManager.getString("ui.solo_se_aceptan_archivos_de_imagen", "Solo se aceptan archivos de imagen (.jpg, .png, .gif) o e-books (.epub, .pdf, .mobi)."));
                    }
                }
            }
            event.setDropCompleted(success);
            event.consume();
        });
        // Cuando el archivo entra en la zona de la imagen, la ponemos medio transparente
        imgPortada.setOnDragEntered(event -> {
            if (event.getDragboard().hasFiles()) {
                imgPortada.setOpacity(0.5);
            }
        });

        // Cuando el archivo sale de la zona (o se suelta), le devolvemos su color normal
        imgPortada.setOnDragExited(event -> {
            imgPortada.setOpacity(1.0);
        });
        // FIN Drag & Drop 

        // Obligar al spinner a convertir a número lo que se escriba, ignorando letras
        javafx.util.converter.IntegerStringConverter converter = new javafx.util.converter.IntegerStringConverter();
        spinnerAnio.getValueFactory().setConverter(converter);
    }

    /**
     * Establece el libro que se va a editar y carga sus datos en la vista.
     *
     * @param libro El objeto {@link Libro} a editar.
     */
    public void setLibro(Libro libro) {
        this.libro = libro;
        cargarDatos();
    }

    /**
     * Establece la ruta del directorio personal del usuario. Esta ruta se
     * utiliza como ubicación base para guardar y cargar los datos de la
     * biblioteca, incluyendo libros, portadas y configuraciones.
     *
     * @param rutaUsuario Ruta absoluta del directorio del usuario.
     */
    public void setRutaUsuario(String rutaUsuario) {
        this.rutaUsuario = rutaUsuario;
    }

    /**
     * Carga los datos de un libro en los controles de edición de la interfaz de
     * usuario. Sincroniza todas las propiedades del libro con los campos
     * correspondientes del formulario.
     *
     */
    private void cargarDatos() {
        if (libro == null) {
            return;
        }

        // Campos de texto básicos
        txtTitulo.setText(libro.getTitulo());
        txtAutor.setText(libro.getAutor());
        txtEditorial.setText(libro.getEditorial());
        txtGenero.setText(libro.getGenero());
        txtIsbn.setText(libro.getIsbn());
        txtUbicacion.setText(libro.getUbicacionFisica() != null ? libro.getUbicacionFisica() : "");
        txtResena.setText(libro.getReseña() != null ? libro.getReseña() : "");

        // Serie y orden
        if (libro.getSerie() != null) {
            txtSerie.setText(libro.getSerie());
        }
        txtOrden.setText(String.valueOf(libro.getOrdenEnSerie()));

        // Año (con manejo de errores)
        try {
            int anio = Integer.parseInt(libro.getAño());
            spinnerAnio.getValueFactory().setValue(anio);
        } catch (NumberFormatException e) {
            spinnerAnio.getValueFactory().setValue(2024); // Valor por defecto
        }

        // Estado de lectura desacoplado
        cmbEstadoLectura.setValue(libro.getEstadoLecturaEnum());

        // Calificación (0-5 estrellas)
        int calif = libro.getCalificacion();
        if (calif >= 0 && calif <= 5) {
            cmbCalificacion.getSelectionModel().select(calif);
        }

        // Estanterías
        modeloEstanterias.setAll(libro.getEstanterias());

        // Portada
        rutaPortadaActual = libro.getPortadaURL();
        cargarImagen(rutaPortadaActual);

        // Estado de posesión
        chkPoseido.setSelected(libro.isPoseido());

        // Archivo digital
        rutaArchivoDigitalActual = libro.getRutaArchivoDigital();
        actualizarVistaArchivoDigital();
    }

    /**
     * Carga y muestra la imagen de portada desde una ruta especificada. Soporta
     * tanto rutas locales como URLs remotas (http/https).
     *
     * @param ruta La ruta del archivo o URL de la imagen.
     */
    private void cargarImagen(String ruta) {
        // Usamos ImageLoader optimizado (aprox 300x450 para edición)
        // ImageLoader se encarga de cargar el default si ruta es null o vacía
        com.bibliohouse.utils.ImageLoader.load(ruta, imgPortada, 300, 450);
    }

    /**
     * Maneja el evento de cambio de portada. Abre un selector de archivos para
     * elegir una imagen local y actualiza la vista previa.
     *
     * @param event El evento de acción que desencadena este método.
     */
    @FXML
    private void cambiarPortada(ActionEvent event) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(LanguageManager.getString("ui.seleccionar_portada", "Seleccionar Portada"));

        // Filtro para ver solo imágenes
        fileChooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(LanguageManager.getString("filechooser.images", "Imágenes"), "*.png", "*.jpg", "*.jpeg", "*.gif"),
                new FileChooser.ExtensionFilter(LanguageManager.getString("filechooser.all_files", "Todos los archivos"), "*.*"));

        // Mostrar diálogo
        File file = fileChooser.showOpenDialog(txtTitulo.getScene().getWindow());

        if (file != null) {
            try {
                // 1. Guardamos la ruta absoluta en la variable temporal
                rutaPortadaActual = file.getAbsolutePath();

                // 2. Cargamos la imagen visualmente para previsualizar usando ImageLoader
                // Reducimos tamaño para que no pese
                com.bibliohouse.utils.ImageLoader.load(rutaPortadaActual, imgPortada, 300, 450);

            } catch (Exception e) {
                mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.no_se_pudo_cargar_la_imagen_2", "No se pudo cargar la imagen seleccionada."));
            }
        }
    }

    /**
     * Establece la lista de todas las estanterías disponibles en el sistema.
     * Llena el ComboBox para permitir al usuario seleccionar estanterías
     * existentes.
     *
     * @param todas Lista de nombres de todas las estanterías.
     */
    public void setEstanteriasDisponibles(List<String> todas) {
        if (todas != null) {
            cmbNuevaEstanteria.getItems().clear();
            cmbNuevaEstanteria.getItems().addAll(todas);
        }
    }

    /**
     * Añade una nueva estantería a la lista del libro. Toma el valor del
     * ComboBox de nuevas estanterías y lo añade si no está vacío ni duplicado.
     *
     * @param event El evento de acción.
     */
    @FXML
    private void anadirEstanteria(ActionEvent event) {
        // Obtenemos el valor escrito o seleccionado
        String nueva = cmbNuevaEstanteria.getValue();
        if (nueva != null && !nueva.trim().isEmpty() && !modeloEstanterias.contains(nueva.trim())) {
            modeloEstanterias.add(nueva.trim());
            cmbNuevaEstanteria.setValue(null); // Limpiar
        }
    }

    /**
     * Elimina la estantería seleccionada de la lista visual del libro.
     *
     * @param event El evento de acción.
     */
    @FXML
    private void eliminarEstanteria(ActionEvent event) {
        String seleccionada = listaEstanterias.getSelectionModel().getSelectedItem();
        if (seleccionada != null) {
            modeloEstanterias.remove(seleccionada);
        }
    }

    /**
     * Guarda los cambios si las validaciones son correctas. Actualiza el objeto
     * libro con la nueva información y cierra la ventana.
     *
     * @param event El clic del botón Guardar.
     */
    @FXML
    private void guardar(ActionEvent event) {
        // Validaciones básicas
        if (txtTitulo.getText().isEmpty()) {
            mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.el_titulo_no_puede_estar_vacio", "El título no puede estar vacío."));
            return;
        }

        // Actualizar objeto Libro
        libro.setTitulo(txtTitulo.getText());
        libro.setAutor(txtAutor.getText());
        libro.setEditorial(txtEditorial.getText());
        libro.setGenero(txtGenero.getText());
        libro.setIsbn(txtIsbn.getText());
        libro.setAño(String.valueOf(spinnerAnio.getValue()));
        libro.setUbicacionFisica(txtUbicacion.getText());

        libro.setSerie(txtSerie.getText());
        double orden = 0.0;
        try {
            if (!txtOrden.getText().isEmpty()) {
                orden = Double.parseDouble(txtOrden.getText().replace(",", "."));
            }
        } catch (NumberFormatException e) {
            // Ignorar
        }
        libro.setOrdenEnSerie(orden);

        libro.setEstadoLecturaEnum(cmbEstadoLectura.getValue());

        // Calificación: obtenemos el índice seleccionado (0=Sin calificar, 1=1
        // estrella...)
        int califIndex = cmbCalificacion.getSelectionModel().getSelectedIndex();
        libro.setCalificacion(califIndex < 0 ? 0 : califIndex);

        // Guardar estanterías
        libro.setEstanterias(new ArrayList<>(modeloEstanterias));

        libro.setReseña(txtResena.getText());

        // Descargar la portada y copiar el e-book pueden tardar (red, archivos
        // grandes): se hace en segundo plano con la ventana bloqueada.
        final String portadaOrigen = rutaPortadaActual;
        final String ebookOrigen = rutaArchivoDigitalActual;
        final boolean poseido = chkPoseido.isSelected();
        final javafx.scene.Parent raiz = txtTitulo.getScene().getRoot();
        raiz.setDisable(true);
        javafx.concurrent.Task<String[]> copia = new javafx.concurrent.Task<>() {
            @Override
            protected String[] call() {
                String portada = portadaOrigen;
                String ebook = ebookOrigen;
                if (rutaUsuario != null && !rutaUsuario.isEmpty()) {
                    portada = com.bibliohouse.utils.ImageLoader.hacerPortadaLocalOffline(portada, libro.getId(), rutaUsuario);
                    ebook = com.bibliohouse.logic.EbookMetadataService.hacerEbookLocalOffline(ebook, libro.getId(), rutaUsuario);
                }
                return new String[]{portada, ebook};
            }
        };
        copia.setOnSucceeded(ev -> {
            String[] rutas = copia.getValue();
            finalizarGuardado(rutas[0], rutas[1], poseido);
        });
        copia.setOnFailed(ev -> {
            LOGGER.log(java.util.logging.Level.WARNING, "No se pudieron copiar los archivos del libro", copia.getException());
            // Se guarda igualmente con las rutas originales
            finalizarGuardado(portadaOrigen, ebookOrigen, poseido);
        });
        com.bibliohouse.utils.Hilos.ejecutar(copia);
    }

    /**
     * Último paso del guardado, en el hilo FX, con las rutas ya copiadas a la
     * carpeta del usuario.
     */
    private void finalizarGuardado(String portada, String ebook, boolean poseido) {
        rutaPortadaActual = portada;
        rutaArchivoDigitalActual = ebook;
        if (portadaExtraidaTemporal != null && !portadaExtraidaTemporal.equals(rutaPortadaActual)) {
            descartarPortadaTemporal();
        }
        portadaExtraidaTemporal = null;

        libro.setPortadaURL(rutaPortadaActual);
        libro.setPoseido(poseido);
        libro.setRutaArchivoDigital(rutaArchivoDigitalActual);
        libro.setEsDigital(rutaArchivoDigitalActual != null && !rutaArchivoDigitalActual.isEmpty());

        libro.marcarModificado();
        guardado = true;
        txtTitulo.getScene().getRoot().setDisable(false);
        cerrar();
    }

    /**
     * Cancela la edición y cierra la ventana sin guardar cambios.
     *
     * @param event El evento de acción.
     */
    @FXML
    private void cancelar(ActionEvent event) {
        guardado = false;
        descartarPortadaTemporal();
        cerrar();
    }

    /**
     * Extrae la portada de un e-book fuera del hilo FX y la muestra al
     * terminar.
     */
    private void extraerPortadaEnSegundoPlano(File file) {
        final String ruta = this.rutaUsuario;
        com.bibliohouse.utils.Hilos.ejecutar(() -> {
            Libro temp = EbookMetadataService.extraerMetadatos(file, ruta);
            String portada = temp != null ? temp.getPortadaURL() : null;
            if (portada == null || portada.isEmpty()) {
                return;
            }
            javafx.application.Platform.runLater(() -> {
                descartarPortadaTemporal();
                rutaPortadaActual = portada;
                portadaExtraidaTemporal = portada;
                com.bibliohouse.utils.ImageLoader.load(rutaPortadaActual, imgPortada, 300, 450);
            });
        });
    }

    /**
     * Borra la portada provisional extraída de un e-book si no llegó a usarse.
     */
    private void descartarPortadaTemporal() {
        if (portadaExtraidaTemporal != null && rutaUsuario != null) {
            File f = new File(portadaExtraidaTemporal);
            if (com.bibliohouse.utils.RutasSeguras.estaDentroDe(new File(rutaUsuario, "covers"), f)) {
                try {
                    java.nio.file.Files.deleteIfExists(f.toPath());
                } catch (java.io.IOException e) {
                    LOGGER.log(java.util.logging.Level.FINE, "No se pudo borrar la portada provisional", e);
                }
            }
        }
        portadaExtraidaTemporal = null;
    }

    /**
     * Cierra la ventana actual de la aplicación. Obtiene la referencia a la
     * ventana a través del campo txtTitulo y la cierra.
     */
    private void cerrar() {
        Stage stage = (Stage) txtTitulo.getScene().getWindow();
        stage.close();
    }

    /**
     * Indica si los cambios fueron guardados exitosamente.
     *
     * @return {@code true} si el usuario pulsó Guardar y la operación fue
     * exitosa, {@code false} en caso contrario.
     */
    public boolean isGuardado() {
        return guardado;
    }

    /**
     * Muestra una alerta modal al usuario.
     *
     * @param titulo El título de la ventana de alerta.
     * @param mensaje El contenido del mensaje a mostrar.
     */
    private void mostrarAlerta(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    /**
     * Busca la portada de un libro en línea utilizando APIs externas (Google
     * Books, OpenLibrary, Inventaire). Realiza la búsqueda en segundo plano
     * para no bloquear la interfaz de usuario.
     *
     * @param event Evento que desencadena la acción (no utilizado
     * directamente).
     */
    @FXML
    private void buscarPortadaOnline(javafx.event.ActionEvent event) {
        String isbn = txtIsbn.getText().trim();
        String titulo = txtTitulo.getText().trim();

        if (isbn.isEmpty() && titulo.isEmpty()) {
            mostrarAlerta(LanguageManager.getString("ui.atencion", "Atención"), LanguageManager.getString("ui.necesitas_tener_escrito_al_menos_el", "Necesitas tener escrito al menos el Título o el ISBN para poder buscar la portada."));
            return;
        }

        btnBuscarPortada.setDisable(true);

        // Reutilizar BusquedaService en lugar de lógica duplicada
        com.bibliohouse.logic.BusquedaService busquedaService = new com.bibliohouse.logic.BusquedaService();

        Thread searchThread = new Thread(() -> {
            try {
                String urlFinal = "";

                // 1. Primer intento: Buscar por ISBN (prioridad para edición exacta)
                if (!isbn.isEmpty()) {
                    urlFinal = busquedaService.buscarImagenPorIsbnDirecto(isbn);
                    if (urlFinal.isEmpty()) {
                        urlFinal = busquedaService.buscarImagenEnApisMasivo(isbn);
                    }
                }

                // 2. Segundo intento: Buscar por título si el ISBN no dio resultados
                if (urlFinal.isEmpty() && !titulo.isEmpty()) {
                    urlFinal = busquedaService.buscarImagenEnApisMasivo(titulo);
                }

                final String portadaDefinitiva = urlFinal;

                javafx.application.Platform.runLater(() -> {
                    btnBuscarPortada.setDisable(false);
                    if (!portadaDefinitiva.isEmpty()) {
                        // Solo se previsualiza la URL (ImageLoader la descarga en
                        // segundo plano). La copia local se hace en guardar():
                        // antes se descargaba aquí, en el hilo de la UI, y se
                        // sobrescribía covers/<id>.jpg aunque luego se cancelara.
                        rutaPortadaActual = portadaDefinitiva;
                        com.bibliohouse.utils.ImageLoader.load(rutaPortadaActual, imgPortada, 300, 450);
                    } else {
                        mostrarAlerta(LanguageManager.getString("ui.sin_resultados", "Sin resultados"), LanguageManager.getString("ui.ninguna_de_las_tres_bases_de", "Ninguna de las tres bases de datos (Google, OpenLibrary, Inventaire) tiene una portada registrada para esta búsqueda. Tendrás que descargarla y añadirla manualmente."));
                    }
                });

            } catch (Exception e) {
                javafx.application.Platform.runLater(() -> {
                    btnBuscarPortada.setDisable(false);
                    mostrarAlerta(LanguageManager.getString("ui.error", "Error"), LanguageManager.getString("ui.error_al_conectar_con_los_servidores", "Error al conectar con los servidores."));
                });
            }
        });

        searchThread.setDaemon(true);
        searchThread.start();
    }

    /**
     * Abre un selector de archivos para adjuntar un e-book (EPUB, PDF, MOBI) al
     * libro actual.
     *
     * @param event El evento de acción.
     */
    @FXML
    private void adjuntarArchivoDigital(javafx.event.ActionEvent event) {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle(LanguageManager.getString("ui.adjuntar_archivo_digital", "Adjuntar archivo digital"));

        fileChooser.getExtensionFilters().addAll(
                new javafx.stage.FileChooser.ExtensionFilter("E-books", "*.epub", "*.pdf", "*.mobi"),
                new javafx.stage.FileChooser.ExtensionFilter(LanguageManager.getString("filechooser.all_files", "Todos los archivos"), "*.*"));

        File file = fileChooser.showOpenDialog(txtTitulo.getScene().getWindow());

        if (file != null && EbookMetadataService.esArchivoEbook(file)) {
            rutaArchivoDigitalActual = file.getAbsolutePath();
            actualizarVistaArchivoDigital();

            // Si la portada está vacía, intentar extraerla del ebook
            if (rutaPortadaActual == null || rutaPortadaActual.isEmpty()) {
                extraerPortadaEnSegundoPlano(file);
            }
        }
    }

    /**
     * Desvincula el archivo digital del libro actual.
     *
     * @param event El evento de acción.
     */
    @FXML
    private void desvincularArchivo(javafx.event.ActionEvent event) {
        rutaArchivoDigitalActual = null;
        actualizarVistaArchivoDigital();
    }

    /**
     * Actualiza la vista del archivo digital (label y botón desvincular).
     */
    private void actualizarVistaArchivoDigital() {
        boolean tiene = rutaArchivoDigitalActual != null && !rutaArchivoDigitalActual.isEmpty();

        if (lblArchivoDigital != null) {
            if (tiene) {
                File f = new File(rutaArchivoDigitalActual);
                lblArchivoDigital.setText(f.getName());
                lblArchivoDigital.setStyle("-fx-text-fill: -color-fg-default; -fx-font-size: 12px;");
            } else {
                lblArchivoDigital.setText(LanguageManager.getString("ui.ninguno", "Ninguno"));
                lblArchivoDigital.setStyle("-fx-text-fill: -color-fg-muted; -fx-font-size: 12px;");
            }
        }

        if (btnDesvincular != null) {
            btnDesvincular.setVisible(tiene);
            btnDesvincular.setManaged(tiene);
        }
    }

}
