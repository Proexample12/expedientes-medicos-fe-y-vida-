package com.fevida.expedientes;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class EdicionPacienteTest {
    @TempDir Path dir;

    @Test
    void actualizaDatosTrasUnaConsultaYConservaElExpediente() throws Exception {
        var puente = new Puente(dir);
        puente.crearPaciente("""
                {"nombre":"Paciente ficticia","fecha_nacimiento":"2000-01-01","telefono":"1111","edad":26}
                """);
        puente.guardarConsulta("""
                {"paciente_id":1,"fecha":"2026-12-07","edad":26,"motivo":"Consulta ficticia","medicamentos":[{"medicamento":"Ejemplo ficticio"}]}
                """);
        String consultas = puente.listarConsultas(1);
        var editado = JsonParser.parseString(puente.actualizarPaciente(1, """
                {"nombre":"Paciente ficticia corregida","telefono":"2222","direccion":"Dirección de prueba","alergias":"Alergia ficticia"}
                """)).getAsJsonObject();
        assertEquals(1, editado.get("id").getAsInt());
        assertEquals("Alergia ficticia", editado.get("alergias").getAsString());
        assertEquals("2000-01-01", editado.get("fecha_nacimiento").getAsString());
        assertEquals("2222", editado.get("telefono").getAsString());
        assertEquals(consultas, puente.listarConsultas(1));
        assertTrue(new Puente(dir).obtenerPaciente(1).contains("Alergia ficticia"));
        assertTrue(puente.buscarPacientes("corregida").contains("Paciente ficticia corregida"));
        assertTrue(puente.actualizarPaciente(1, "{\"nombre\":\" \",\"alergias\":null}").contains("error"));
        assertTrue(puente.obtenerPaciente(1).contains("Alergia ficticia"));
        var sinAlergia = JsonParser.parseString(puente.actualizarPaciente(1, "{\"alergias\":null,\"edad\":30}")).getAsJsonObject();
        assertFalse(sinAlergia.has("alergias") && !sinAlergia.get("alergias").isJsonNull());
        assertEquals(30, sinAlergia.get("edad").getAsInt());
        assertFalse(sinAlergia.has("fecha_nacimiento") && !sinAlergia.get("fecha_nacimiento").isJsonNull());
        assertEquals(consultas, puente.listarConsultas(1));
        assertTrue(puente.actualizarPaciente(999, "{\"nombre\":\"Otra ficticia\"}").contains("error"));
    }
}

