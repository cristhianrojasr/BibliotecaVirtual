package com.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.exception.EntidadDuplicadaException;
import com.biblioteca.exception.EntidadEnUsoException;
import com.biblioteca.exception.ValidacionException;
import com.biblioteca.model.Editorial;
import com.biblioteca.repository.EditorialRepository;
import com.biblioteca.repository.LibroRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Service
@Transactional
public class EditorialService {

    private final EditorialRepository editorialRepository;
    private final LibroRepository libroRepository;

    @Transactional(readOnly = true)
    public List<Editorial> listarTodos() {
        return editorialRepository.findAll();
    }

    public Editorial guardar(Editorial editorial) {
        validar(editorial);
        boolean duplicado = (editorial.getIdEditorial() == null)
                ? editorialRepository.existsByNombreIgnoreCase(editorial.getNombre())
                : editorialRepository.existsByNombreIgnoreCaseAndIdEditorialNot(
                        editorial.getNombre(), editorial.getIdEditorial());
        if (duplicado) {
            throw new EntidadDuplicadaException(
                    "Ya existe una editorial con el nombre '" + editorial.getNombre() + "'.");
        }
        Editorial guardado = editorialRepository.save(editorial);
        log.info("Editorial guardada: {}", guardado);
        return guardado;
    }

    public void eliminar(Integer idEditorial) {
        long librosAsociados = libroRepository.countByEditorial_IdEditorial(idEditorial);
        if (librosAsociados > 0) {
            throw new EntidadEnUsoException(
                    "No se puede eliminar la editorial: tiene " + librosAsociados + " libro(s) asociado(s).");
        }
        editorialRepository.deleteById(idEditorial);
        log.info("Editorial eliminada: id={}", idEditorial);
    }

    private void validar(Editorial editorial) {
        if (editorial.getNombre() == null || editorial.getNombre().isBlank()) {
            throw new ValidacionException("El nombre de la editorial es obligatorio.");
        }
        if (editorial.getNombre().length() > 150) {
            throw new ValidacionException("El nombre de la editorial no puede superar 150 caracteres.");
        }
    }
}
