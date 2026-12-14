package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ActualizacionTest {
    @TempDir Path dir;

    private void baseAnterior() throws Exception {
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("expedientes.db")); var s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("CREATE TABLE pacientes(id INTEGER PRIMARY KEY AUTOINCREMENT,nombre TEXT NOT NULL,fecha_nacimiento TEXT,telefono TEXT,direccion TEXT,alergias TEXT,creado TEXT DEFAULT (datetime('now','localtime')),edad INTEGER)");
            s.execute("CREATE TABLE consultas(id INTEGER PRIMARY KEY AUTOINCREMENT,paciente_id INTEGER NOT NULL REFERENCES pacientes(id),fecha TEXT NOT NULL,hora TEXT,peso REAL,talla REAL,imc REAL,pa TEXT,fc INTEGER,fr INTEGER,temperatura REAL,spo2 INTEGER,motivo TEXT,diagnostico TEXT,indicaciones TEXT,otros_examenes TEXT,proxima_cita_fecha TEXT,proxima_cita_hora TEXT,edad INTEGER,peso_unidad TEXT DEFAULT 'kg',peso_registrado REAL)");
            s.execute("CREATE TABLE examenes_lab(id INTEGER PRIMARY KEY,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,glob_blancos REAL,neutrofilos REAL,linfocitos REAL,eosinofilos REAL,hemoglobina REAL,hematocrito REAL,plaquetas REAL)");
            s.execute("CREATE TABLE medicamentos_consulta(id INTEGER PRIMARY KEY,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,orden INTEGER NOT NULL,medicamento TEXT NOT NULL,dosis TEXT,frecuencia TEXT,duracion TEXT)");
            s.execute("CREATE TABLE inasistencias(id INTEGER PRIMARY KEY AUTOINCREMENT,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,fecha TEXT NOT NULL,hora TEXT NOT NULL DEFAULT '',registrado TEXT NOT NULL DEFAULT (datetime('now','localtime')),origen TEXT NOT NULL DEFAULT 'manual',UNIQUE(consulta_id,fecha,hora))");
            s.execute("CREATE TABLE asistencias(id INTEGER PRIMARY KEY AUTOINCREMENT,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,fecha TEXT NOT NULL,hora TEXT NOT NULL DEFAULT '',UNIQUE(consulta_id,fecha,hora))");
            s.execute("INSERT INTO pacientes(id,nombre,edad,telefono,direccion,alergias) VALUES(7,'Paciente ficticia anterior',45,'0000','Dirección ficticia','Dato ficticio anterior')");
            s.execute("INSERT INTO consultas(id,paciente_id,fecha,peso,peso_unidad,peso_registrado,motivo,diagnostico,otros_examenes) VALUES(11,7,'2026-11-01',70,'kg',70,'Consulta anterior ficticia','Diagnóstico ficticio','Resultado previo')");
            s.execute("INSERT INTO examenes_lab VALUES(17,11,7400,60,30,2,13,40,220000)");
            s.execute("INSERT INTO medicamentos_consulta VALUES(21,11,1,'Medicamento ficticio','Dosis ficticia','Frecuencia ficticia','Duración ficticia')");
            s.execute("INSERT INTO inasistencias(consulta_id,fecha,hora) VALUES(11,'2026-10-01','09:00')");
            s.execute("INSERT INTO asistencias(consulta_id,fecha,hora) VALUES(11,'2026-09-01','09:00')");
        }
    }

    private Map<String, List<List<String>>> datos(Path db) throws Exception {
        var tablas = new LinkedHashMap<String, List<List<String>>>();
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + db); var s = c.createStatement()) {
            for (String tabla : List.of("pacientes", "consultas", "examenes_lab", "medicamentos_consulta", "inasistencias", "asistencias", "sqlite_sequence")) {
                var filas = new ArrayList<List<String>>();
                try (var r = s.executeQuery("SELECT * FROM " + tabla + " ORDER BY 1")) {
                    while (r.next()) {
                        var fila = new ArrayList<String>();
                        for (int i = 1; i <= r.getMetaData().getColumnCount(); i++) {
                            if (!Set.of("app", "glob_rojos").contains(r.getMetaData().getColumnName(i))) fila.add(r.getString(i));
                        }
                        filas.add(fila);
                    }
                }
                tablas.put(tabla, filas);
            }
        }
        return tablas;
    }

    private List<Path> respaldos() throws Exception {
        try (var archivos = Files.list(dir.resolve("respaldos"))) {
            return archivos.filter(p -> p.getFileName().toString().startsWith("antes-actualizacion-")).toList();
        }
    }

    @Test void migraLaBaseExistenteConRespaldoYConservaTodosLosRegistros() throws Exception {
        baseAnterior();
        var antes = datos(dir.resolve("expedientes.db"));
        var puente = new Puente(dir);
        assertEquals(antes, datos(dir.resolve("expedientes.db")));
        assertEquals(1, respaldos().size());
        assertEquals(antes, datos(respaldos().getFirst()));
        try (var c = DriverManager.getConnection("jdbc:sqlite:" + respaldos().getFirst()); var s = c.createStatement();
             var r = s.executeQuery("SELECT count(*) FROM pragma_table_info('pacientes') WHERE name='app'")) {
            assertTrue(r.next());
            assertEquals(0, r.getInt(1)); // El respaldo corresponde a la base ANTES de migrar.
        }
        assertFalse(puente.actualizarPaciente(7, "{\"app\":\"Antecedente ficticio\"}").contains("error"));
        assertFalse(puente.actualizarExamenes(11, "{\"laboratorio\":{\"glob_rojos\":4.7,\"glob_blancos\":7400,\"hemoglobina\":13},\"otros_examenes\":\"Resultado previo\"}").contains("error"));
        var reabierto = new Puente(dir);
        assertEquals("Antecedente ficticio", JsonParser.parseString(reabierto.obtenerPaciente(7)).getAsJsonObject().get("app").getAsString());
        var consulta = JsonParser.parseString(reabierto.listarConsultas(7)).getAsJsonArray().get(0).getAsJsonObject();
        assertEquals(11, consulta.get("id").getAsInt());
        assertEquals(4.7, consulta.getAsJsonArray("laboratorio").get(0).getAsJsonObject().get("glob_rojos").getAsDouble());
        assertEquals(1, respaldos().size()); // Volver a abrir no repite la migración.
    }

    @Test void siFallaElRespaldoNoModificaLaBase() throws Exception {
        baseAnterior();
        byte[] antes = Files.readAllBytes(dir.resolve("expedientes.db"));
        Files.writeString(dir.resolve("respaldos"), "Obstáculo ficticio para probar permisos/ruta");
        assertThrows(Exception.class, () -> new Puente(dir));
        assertArrayEquals(antes, Files.readAllBytes(dir.resolve("expedientes.db")));
    }

    @Test void nuevosDatosSeGuardanSeEditanYSePuedenDejarSinRegistrar() throws Exception {
        var puente = new Puente(dir);
        assertFalse(puente.crearPaciente("{\"nombre\":\"Prueba ficticia\",\"app\":\"Antecedente inicial ficticio\"}").contains("error"));
        assertFalse(puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-01\",\"laboratorio\":{\"glob_rojos\":4.5,\"hemoglobina\":13}}").contains("error"));
        assertFalse(puente.actualizarConsulta(1, "{\"paciente_id\":1,\"fecha\":\"2026-12-01\",\"laboratorio\":{\"glob_rojos\":4.8,\"hemoglobina\":13}}").contains("error"));
        assertEquals(4.8, JsonParser.parseString(new Puente(dir).listarConsultas(1)).getAsJsonArray().get(0).getAsJsonObject().getAsJsonArray("laboratorio").get(0).getAsJsonObject().get("glob_rojos").getAsDouble());
        assertFalse(puente.actualizarPaciente(1, "{\"app\":null}").contains("error"));
        assertFalse(puente.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-02\"}").contains("error"));
    }
}
