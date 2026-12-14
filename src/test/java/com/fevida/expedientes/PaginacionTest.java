package com.fevida.expedientes;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class PaginacionTest {
    @TempDir Path dir;

    @Test
    void permiteRecorrerMasDeQuinientosPacientesYBuscarEnTodos() throws Exception {
        var puente = new Puente(dir);
        try (var db = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("expedientes.db"));
             var insertar = db.prepareStatement("INSERT INTO pacientes(nombre) VALUES (?)")) {
            db.setAutoCommit(false);
            for (int numero = 1; numero <= 525; numero++) {
                insertar.setString(1, "Paciente ficticio " + numero);
                insertar.executeUpdate();
            }
            db.commit();
        }
        var encontrados = new HashSet<Integer>();
        for (int pagina = 0; pagina < 11; pagina++) {
            var resultado = JsonParser.parseString(puente.paginaPacientes("", pagina)).getAsJsonObject();
            assertEquals(525, resultado.get("total").getAsInt());
            assertEquals(pagina, resultado.get("pagina").getAsInt());
            var pacientes = resultado.getAsJsonArray("pacientes");
            assertEquals(pagina == 10 ? 25 : 50, pacientes.size());
            for (var paciente : pacientes) assertTrue(encontrados.add(paciente.getAsJsonObject().get("id").getAsInt()));
        }
        assertEquals(525, encontrados.size());
        var busqueda = JsonParser.parseString(puente.paginaPacientes("ficticio 525", 8)).getAsJsonObject();
        assertEquals(1, busqueda.get("total").getAsInt());
        assertEquals(0, busqueda.get("pagina").getAsInt());
        assertEquals("Paciente ficticio 525", busqueda.getAsJsonArray("pacientes").get(0).getAsJsonObject().get("nombre").getAsString());
        var vacia = JsonParser.parseString(puente.paginaPacientes("sin coincidencias", -1)).getAsJsonObject();
        assertEquals(0, vacia.get("total").getAsInt());
        assertEquals(0, vacia.get("pagina").getAsInt());
        assertTrue(vacia.getAsJsonArray("pacientes").isEmpty());
    }
}

