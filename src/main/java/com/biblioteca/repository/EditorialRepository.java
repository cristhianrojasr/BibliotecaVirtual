package com.biblioteca.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.biblioteca.model.Editorial;

public interface EditorialRepository extends JpaRepository<Editorial, Integer> {

    boolean existsByNombreIgnoreCase(String nombre);

    boolean existsByNombreIgnoreCaseAndIdEditorialNot(String nombre, Integer idEditorial);
}
