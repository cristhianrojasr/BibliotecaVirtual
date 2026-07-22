package com.biblioteca.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.exception.EntidadDuplicadaException;
import com.biblioteca.exception.EntidadEnUsoException;
import com.biblioteca.exception.ValidacionException;
import com.biblioteca.model.Autor;
import com.biblioteca.repository.AutorRepository;
import com.biblioteca.repository.LibroRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
@Service
@Transactional
public class AutorService {

    private final AutorRepository autorRepository;
    private final LibroRepository libroRepository;

    @Transactional(readOnly = true)
    public List<Autor> listarTodos() {
        return autorRepository.findAll();
    }

    public Autor guardar(Autor autor) {
        validar(autor);
        boolean duplicado = (autor.getIdAutor() == null)
                ? autorRepository.existsByNombreIgnoreCase(autor.getNombre())
                : autorRepository.existsByNombreIgnoreCaseAndIdAutorNot(autor.getNombre(), autor.getIdAutor());
        if (duplicado) {
            throw new EntidadDuplicadaException(
                    "Ya existe un autor con el nombre '" + autor.getNombre() + "'.");
        }
        Autor guardado = autorRepository.save(autor);
        log.info("Autor guardado: {}", guardado);
        return guardado;
    }

    public void eliminar(Integer idAutor) {
        long librosAsociados = libroRepository.countByAutor_IdAutor(idAutor);
        if (librosAsociados > 0) {
            throw new EntidadEnUsoException(
                    "No se puede eliminar el autor: tiene " + librosAsociados + " libro(s) asociado(s).");
        }
        autorRepository.deleteById(idAutor);
        log.info("Autor eliminado: id={}", idAutor);
    }

    private void validar(Autor autor) {
        if (autor.getNombre() == null || autor.getNombre().isBlank()) {
            throw new ValidacionException("El nombre del autor es obligatorio.");
        }
        if (autor.getNombre().length() > 150) {
            throw new ValidacionException("El nombre del autor no puede superar 150 caracteres.");
        }
    }
}
