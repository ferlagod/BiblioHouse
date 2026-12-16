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
package com.bibliohouse.logic;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Servicio encargado de gestionar las operaciones de préstamos, devoluciones y
 * comprobación de vencimientos.
 *
 * @author ferlagod (Fernando Lago Dávila)
 * @version 2.3
 */
public class PrestamoService {

    private static final Logger LOGGER = Logger.getLogger(PrestamoService.class.getName());

    private final JsonManager jsonManager;
    private final List<Prestamo> listaPrestamosCompleta;
    private final List<Libro> listaLibrosCompleta;

    /**
     * Crea una nueva instancia de PrestamoService con las dependencias
     * necesarias para gestionar préstamos de libros.
     *
     * @param jsonManager Gestor de persistencia para guardar y cargar datos de
     * préstamos y libros.
     * @param listaPrestamosCompleta Lista completa de préstamos (activos e
     * históricos) de la biblioteca.
     * @param listaLibrosCompleta Lista completa de libros disponibles en la
     * biblioteca.
     */
    public PrestamoService(JsonManager jsonManager, List<Prestamo> listaPrestamosCompleta, List<Libro> listaLibrosCompleta) {
        this.jsonManager = jsonManager;
        this.listaPrestamosCompleta = listaPrestamosCompleta;
        this.listaLibrosCompleta = listaLibrosCompleta;
    }

    /**
     * Valida y realiza un préstamo, restando el stock correspondiente.
     *
     * @param libroOriginal El libro a prestar.
     * @param socio El socio que toma prestado el libro.
     * @return El préstamo registrado si tiene éxito.
     * @throws IllegalArgumentException si no hay stock o si el socio ya tiene
     * el libro.
     */
    public Prestamo realizarPrestamo(Libro libroOriginal, Socio socio) throws IllegalArgumentException {
        if (libroOriginal == null || socio == null) {
            throw new IllegalArgumentException(LanguageManager.getString("loan.error.null", "El libro y el socio no pueden ser nulos."));
        }

        if (libroOriginal.getCantidad() <= 0) {
            throw new IllegalArgumentException(LanguageManager.getString("loan.error.no_stock", "No quedan ejemplares disponibles de este libro."));
        }

        // Evitar duplicados
        boolean yaLoTiene = listaPrestamosCompleta.stream()
                .anyMatch(p -> {
                    if (p.getNumeroSocio() == socio.getNumeroSocio() && p.getFechaDevolucion() == null) {
                        if (p.getLibroId() != null) {
                            return p.getLibroId().equals(libroOriginal.getId());
                        } else {
                            return p.getTituloLibro() != null && p.getTituloLibro().equals(libroOriginal.getTitulo());
                        }
                    }
                    return false;
                });

        if (yaLoTiene) {
            throw new IllegalArgumentException(String.format(LanguageManager.getString("loan.error.duplicate", "%s ya tiene una copia activa de este libro."), socio.getNombre()));
        }

        Prestamo nuevoPrestamo = new Prestamo(libroOriginal, socio);
        listaPrestamosCompleta.add(nuevoPrestamo);
        libroOriginal.setCantidad(libroOriginal.getCantidad() - 1);
        libroOriginal.marcarModificado();

        jsonManager.guardarPrestamos(new ArrayList<>(listaPrestamosCompleta));
        jsonManager.guardarLibros(new ArrayList<>(listaLibrosCompleta));

        return nuevoPrestamo;
    }

    /**
     * Marca un préstamo como devuelto y repone el stock.
     *
     * @param p El préstamo a devolver.
     * @throws IllegalArgumentException si ya estaba devuelto o si no es válido.
     */
    public void marcarDevuelto(Prestamo p) throws IllegalArgumentException {
        if (p == null) {
            throw new IllegalArgumentException(LanguageManager.getString("loan.error.null_loan", "El préstamo proporcionado es nulo."));
        }
        if (p.getFechaDevolucion() != null) {
            throw new IllegalArgumentException(String.format(LanguageManager.getString("loan.error.already_returned", "Este préstamo ya figura como devuelto el %s"), p.getFechaDevolucionFormateada()));
        }

        p.setFechaDevolucion(LocalDate.now());

        buscarLibroDelPrestamo(p)
                .ifPresentOrElse(
                        libro -> {
                            libro.setCantidad(libro.getCantidad() + 1);
                            libro.marcarModificado();
                            LOGGER.log(Level.INFO, "Stock devuelto para el libro: {0}", libro.getTitulo());
                        },
                        () -> LOGGER.log(Level.WARNING, "No se encontró el libro con ID {0} para devolver stock.", p.getLibroId())
                );

        jsonManager.guardarPrestamos(new ArrayList<>(listaPrestamosCompleta));
        jsonManager.guardarLibros(new ArrayList<>(listaLibrosCompleta));
    }

    /**
     * Localiza el libro de un préstamo: por id y, en préstamos antiguos sin
     * {@code libroId}, por ISBN o, en último caso, por título.
     */
    java.util.Optional<Libro> buscarLibroDelPrestamo(Prestamo p) {
        String libroId = p.getLibroId();
        if (libroId != null && !libroId.isBlank()) {
            java.util.Optional<Libro> porId = listaLibrosCompleta.stream()
                    .filter(l -> java.util.Objects.equals(l.getId(), libroId))
                    .findFirst();
            if (porId.isPresent()) {
                return porId;
            }
        }
        String isbn = p.getIsbnLibro();
        if (isbn != null && !isbn.isBlank()) {
            java.util.Optional<Libro> porIsbn = listaLibrosCompleta.stream()
                    .filter(l -> l.getIsbn() != null && l.getIsbn().trim().equalsIgnoreCase(isbn.trim()))
                    .findFirst();
            if (porIsbn.isPresent()) {
                return porIsbn;
            }
        }
        String titulo = p.getTituloLibro();
        if (titulo != null && !titulo.isBlank()) {
            return listaLibrosCompleta.stream()
                    .filter(l -> l.getTitulo() != null && l.getTitulo().trim().equalsIgnoreCase(titulo.trim()))
                    .findFirst();
        }
        return java.util.Optional.empty();
    }

    /**
     * Obtiene una lista de préstamos que han sobrepasado su fecha límite.
     *
     * @param dueDaysLimit Límite de días para considerar un préstamo vencido.
     * @return Lista de préstamos vencidos.
     */
    public List<Prestamo> obtenerPrestamosVencidos(int dueDaysLimit) {
        return listaPrestamosCompleta.stream()
                .filter(p -> p.getFechaDevolucion() == null)
                .filter(p -> p.getFechaPrestamo() != null)
                .filter(p -> p.getFechaPrestamo().isBefore(LocalDate.now().minusDays(dueDaysLimit)))
                .collect(Collectors.toList());
    }

    /**
     * Calcula los días de retraso para un préstamo vencido.
     *
     * @param p El préstamo vencido.
     * @param dueDaysLimit Límite de días configurado.
     * @return Días de retraso.
     */
    public long calcularDiasRetraso(Prestamo p, int dueDaysLimit) {
        if (p.getFechaPrestamo() == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(p.getFechaPrestamo().plusDays(dueDaysLimit), LocalDate.now());
    }
}
