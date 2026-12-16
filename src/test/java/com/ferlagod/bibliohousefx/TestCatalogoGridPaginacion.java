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

import com.bibliohouse.logic.Libro;
import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.layout.FlowPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para validar la paginación y virtualización del catálogo en
 * CatalogoGridController.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class TestCatalogoGridPaginacion {

    @BeforeAll
    public static void initJavaFX() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit ya inicializado
        }
    }

    private ObservableList<Libro> crearListaLibros(int cantidad) {
        List<Libro> lista = new ArrayList<>();
        for (int i = 1; i <= cantidad; i++) {
            Libro libro = new Libro();
            libro.setTitulo("Libro de Prueba #" + i);
            libro.setAutor("Autor #" + i);
            libro.setPoseido(true);
            lista.add(libro);
        }
        return FXCollections.observableArrayList(lista);
    }

    @Test
    @DisplayName("Debe calcular correctamente el total de páginas según el tamaño de página")
    public void testCalculoTotalPaginas() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(100));
        controller.setLibrosPorPagina(48);

        controller.refrescarCuadricula();

        assertEquals(100, controller.getTotalLibrosFiltrados());
        assertEquals(3, controller.getTotalPaginas(), "100 libros con página de 48 deben generar 3 páginas");
        assertEquals(1, controller.getPaginaActual());
        assertEquals(48, controller.getPanelMisLibros().getChildren().size(), "La página 1 debe contener 48 tarjetas");
    }

    @Test
    @DisplayName("Debe navegar secuencialmente entre páginas y ajustar el número de tarjetas en la última página")
    public void testNavegacionSecuencial() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(100));
        controller.setLibrosPorPagina(48);
        controller.refrescarCuadricula();

        // Navegar a la página 2
        controller.irPaginaSiguiente();
        assertEquals(2, controller.getPaginaActual());
        assertEquals(48, controller.getPanelMisLibros().getChildren().size(), "La página 2 debe tener 48 tarjetas");

        // Navegar a la página 3 (última página: 100 - 96 = 4 tarjetas)
        controller.irPaginaSiguiente();
        assertEquals(3, controller.getPaginaActual());
        assertEquals(4, controller.getPanelMisLibros().getChildren().size(), "La última página debe tener exactamente 4 tarjetas");

        // Intentar avanzar más allá de la última página no debe cambiar de página
        controller.irPaginaSiguiente();
        assertEquals(3, controller.getPaginaActual());

        // Retroceder a página 2
        controller.irPaginaAnterior();
        assertEquals(2, controller.getPaginaActual());

        // Saltar a la primera página
        controller.irPrimeraPagina();
        assertEquals(1, controller.getPaginaActual());

        // Saltar a la última página
        controller.irUltimaPagina();
        assertEquals(3, controller.getPaginaActual());
    }

    @Test
    @DisplayName("Cambiar el tamaño de página debe recalcular el total de páginas y clampar la página actual")
    public void testCambioTamanoPagina() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(100));

        // Con 24 libros por página -> 5 páginas
        controller.setLibrosPorPagina(24);
        controller.refrescarCuadricula();
        assertEquals(5, controller.getTotalPaginas());

        // Ir a la página 5
        controller.irUltimaPagina();
        assertEquals(5, controller.getPaginaActual());

        // Cambiar a 96 libros por página -> 2 páginas (página actual debe clampar a 2)
        controller.setLibrosPorPagina(96);
        controller.refrescarCuadricula();
        assertEquals(2, controller.getTotalPaginas());
        assertEquals(2, controller.getPaginaActual(), "La página actual debe clampar al nuevo total de páginas");
    }

    @Test
    @DisplayName("Modo 'Todos' en cuadrícula: 1 sola página, con las tarjetas creadas por lotes al desplazarse")
    public void testModoTodos() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(50));
        controller.setLibrosPorPagina(Integer.MAX_VALUE);

        controller.refrescarCuadricula();

        assertEquals(1, controller.getTotalPaginas());
        assertEquals(1, controller.getPaginaActual());
        // No se crean de golpe miles de tarjetas: primero un lote...
        assertEquals(CatalogoGridController.LOTE_CONTINUO, controller.getPanelMisLibros().getChildren().size());
        // ...y el resto al llegar al final del scroll
        assertTrue(controller.cargarMasContinuo());
        assertEquals(50, controller.getPanelMisLibros().getChildren().size());
        assertFalse(controller.cargarMasContinuo());
    }

    @Test
    @DisplayName("Se restauran y se recuerdan la vista, el orden, el chip y el tamaño de página")
    public void testPreferenciasRecordadas() {
        java.util.Map<String, String> prefs = new java.util.HashMap<>();
        prefs.put("catalogo.orden", "autor");
        prefs.put("catalogo.chip", "LEYENDO");
        prefs.put("catalogo.por_pagina", "24");
        prefs.put("catalogo.vista", "lista");

        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setPreferencias(prefs);

        assertEquals("autor", controller.getOrdenActual());
        assertEquals(CatalogoGridController.FiltroChip.LEYENDO, controller.getFiltroChipActual());
        assertEquals(24, controller.getLibrosPorPagina());
        assertTrue(controller.isVistaLista());

        // Los cambios posteriores se escriben en el mismo mapa
        controller.ordenarPorAnio();
        controller.filtrarChipTodos();
        controller.cambiarAVistaCuadricula();
        assertEquals("anio", prefs.get("catalogo.orden"));
        assertEquals("TODOS", prefs.get("catalogo.chip"));
        assertEquals("cuadricula", prefs.get("catalogo.vista"));
    }

    @Test
    @DisplayName("La búsqueda rápida encuentra por ISBN sin guiones, género, serie y sin tildes")
    public void testBusquedaAmpliada() {
        Libro l = new Libro();
        l.setTitulo("Cien años de soledad");
        l.setAutor("Gabriel García Márquez");
        l.setIsbn("978-84-376-0494-7");
        l.setGenero("Realismo mágico");
        l.setSerie("Macondo");

        java.util.function.Predicate<String> busca = q -> CatalogoGridController.coincideBusqueda(l,
                com.bibliohouse.utils.TextoUtil.normalizarBusqueda(q));
        assertTrue(busca.test("garcia marquez"));
        assertTrue(busca.test("9788437604947"), "ISBN sin guiones");
        assertTrue(busca.test("84-376"), "Fragmento de ISBN con guiones");
        assertTrue(busca.test("magico"), "Género sin tildes");
        assertTrue(busca.test("MACONDO"), "Serie sin distinguir mayúsculas");
        assertFalse(busca.test("tolkien"));
        assertTrue(busca.test(""), "Consulta vacía coincide siempre");
    }

    @Test
    @DisplayName("El texto de búsqueda cacheado se actualiza al editar el libro y no mezcla campos")
    public void testCacheBusquedaSeInvalida() {
        Libro l = new Libro();
        l.setTitulo("Dune");
        l.setAutor("Herbert");
        java.util.function.Predicate<String> busca = q -> CatalogoGridController.coincideBusqueda(l,
                com.bibliohouse.utils.TextoUtil.normalizarBusqueda(q));
        assertTrue(busca.test("dune"));
        l.setTitulo("Fundación");
        assertFalse(busca.test("dune"), "Tras editar ya no debe encontrarse por el título antiguo");
        assertTrue(busca.test("fundacion"));
        assertFalse(busca.test("fundacion herbert"), "Una consulta no coincide entre dos campos");
    }

    @Test
    @DisplayName("Las acciones rápidas se adaptan a cada libro")
    public void testAccionesRapidas() {
        CatalogoGridController controller = new CatalogoGridController();

        Libro fisico = new Libro();
        fisico.setTitulo("Físico pendiente");
        fisico.setEstadoLecturaEnum(com.bibliohouse.logic.EstadoLectura.PENDIENTE);
        List<String> accionesFisico = controller.crearAccionesRapidas(fisico, new FlowPane()).getChildren().stream()
                .map(n -> n.getAccessibleText()).toList();
        assertEquals(List.of("Marcar como leído", "Prestar", "Más acciones"), accionesFisico);

        Libro ebook = new Libro();
        ebook.setTitulo("E-book leído");
        ebook.setEsDigital(true);
        ebook.setRutaArchivoDigital("/tmp/libro.epub");
        ebook.setEstadoLecturaEnum(com.bibliohouse.logic.EstadoLectura.LEIDO);
        List<String> accionesEbook = controller.crearAccionesRapidas(ebook, new FlowPane()).getChildren().stream()
                .map(n -> n.getAccessibleText()).toList();
        assertEquals(List.of("Leer", "Más acciones"), accionesEbook);
    }

    @Test
    @DisplayName("Selección múltiple: alternar, rango, todo, acciones en lote y poda al filtrar")
    public void testSeleccionMultiple() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        ObservableList<Libro> libros = crearListaLibros(10);
        controller.setListaLibrosCompleta(libros);
        controller.setLibrosPorPagina(4);
        controller.refrescarCuadricula();
        // Orden A-Z: #1, #10, #2, #3, ... (comparación de texto)
        List<Libro> orden = new ArrayList<>(libros);
        orden.sort(java.util.Comparator.comparing(Libro::getTitulo, String::compareToIgnoreCase));

        controller.seleccionarSolo(orden.get(1));
        controller.seleccionarRango(orden.get(6));
        assertEquals(orden.subList(1, 7), controller.getSeleccion(), "Mayús+clic selecciona el rango, también de otras páginas");

        controller.alternarSeleccion(orden.get(3));
        assertEquals(5, controller.getSeleccion().size());
        assertFalse(controller.getSeleccion().contains(orden.get(3)));

        long marcadas = controller.getPanelMisLibros().getChildren().stream()
                .filter(n -> n.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("selected")))
                .count();
        assertEquals(2, marcadas, "En la página 1 (4 tarjetas) están seleccionadas la 2.ª y la 3.ª");

        controller.marcarSeleccionComo(com.bibliohouse.logic.EstadoLectura.LEIDO);
        assertTrue(controller.getSeleccion().stream().allMatch(l -> l.getEstadoLecturaEnum() == com.bibliohouse.logic.EstadoLectura.LEIDO));

        controller.anadirSeleccionAEstanteria("Favoritos");
        controller.anadirSeleccionAEstanteria("Favoritos");
        assertTrue(controller.getSeleccion().stream().allMatch(l -> l.getEstanterias().equals(List.of("Favoritos"))),
                "La estantería se añade una sola vez");

        controller.seleccionarTodo();
        assertEquals(10, controller.getSeleccion().size());

        // Al filtrar, la selección se queda solo con los libros visibles
        controller.filtrarChipLeidos();
        assertEquals(5, controller.getSeleccion().size());

        controller.limpiarSeleccion();
        assertTrue(controller.getSeleccion().isEmpty());
    }

    @Test
    @DisplayName("Scroll continuo: carga por lotes y conserva lo cargado al refrescar datos")
    public void testScrollContinuo() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(100));
        assertTrue(controller.isModoContinuo(), "El scroll continuo es el modo por defecto");

        controller.refrescarCuadricula();
        assertEquals(CatalogoGridController.LOTE_CONTINUO, controller.getPanelMisLibros().getChildren().size());
        assertEquals(1, controller.getTotalPaginas());

        assertTrue(controller.cargarMasContinuo());
        assertEquals(96, controller.getPanelMisLibros().getChildren().size());
        assertTrue(controller.cargarMasContinuo());
        assertEquals(100, controller.getPanelMisLibros().getChildren().size());
        assertFalse(controller.cargarMasContinuo(), "No hay más libros que cargar");

        // Un cambio de datos no debe devolver al usuario al principio
        controller.refrescarCuadricula();
        assertEquals(100, controller.getPanelMisLibros().getChildren().size());

        // Un cambio de filtro u orden sí vuelve al primer lote
        controller.ordenarPorAutor();
        assertEquals(CatalogoGridController.LOTE_CONTINUO, controller.getPanelMisLibros().getChildren().size());
    }

    @Test
    @DisplayName("Ordenar por recientes muestra primero el último libro añadido")
    public void testOrdenPorRecientes() {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        controller.setListaLibrosCompleta(crearListaLibros(5));
        controller.setLibrosPorPagina(48);

        controller.ordenarPorReciente();

        List<String> titulos = controller.getPanelMisLibros().getChildren().stream()
                .map(n -> n.getAccessibleText())
                .toList();
        assertEquals(5, titulos.size());
        assertTrue(titulos.get(0).startsWith("Libro: Libro de Prueba #5"), titulos.get(0));
        assertTrue(titulos.get(4).startsWith("Libro: Libro de Prueba #1"), titulos.get(4));
    }

    @Test
    @DisplayName("La cuadrícula y la tabla usan cada una su propio nodo de estado vacío")
    public void testEstadoVacioNoCompartido() throws Exception {
        CatalogoGridController controller = new CatalogoGridController();
        controller.setPanelMisLibros(new FlowPane());
        javafx.scene.control.TableView<Libro> tabla = new javafx.scene.control.TableView<>();
        java.lang.reflect.Field campo = CatalogoGridController.class.getDeclaredField("tablaMisLibros");
        campo.setAccessible(true);
        campo.set(controller, tabla);
        controller.setListaLibrosCompleta(FXCollections.observableArrayList());

        controller.refrescarCuadricula();

        assertEquals(1, controller.getPanelMisLibros().getChildren().size());
        javafx.scene.Node vacioCuadricula = controller.getPanelMisLibros().getChildren().get(0);
        assertTrue(vacioCuadricula.getStyleClass().contains("catalog-empty-state"));
        assertNotNull(tabla.getPlaceholder());
        assertNotSame(vacioCuadricula, tabla.getPlaceholder(),
                "Si se comparte el nodo, la tabla lo saca de la cuadrícula y esta queda en blanco");
        assertSame(controller.getPanelMisLibros(), vacioCuadricula.getParent());
    }
}
