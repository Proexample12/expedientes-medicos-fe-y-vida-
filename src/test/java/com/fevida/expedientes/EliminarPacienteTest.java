package com.fevida.expedientes;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class EliminarPacienteTest {
    @TempDir Path dir;

    @Test
    void borraElExpedienteCompletoYRevierteSiFalla() throws Exception {
        var puente=new Puente(dir);
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio a eliminar\"}");
        puente.crearPaciente("{\"nombre\":\"Paciente ficticio a conservar\"}");
        String ayer=LocalDate.now().minusDays(1).toString();
        String hoy=LocalDate.now().toString();
        String base="""
                {"paciente_id":%d,"fecha":"2026-01-01","motivo":"Consulta ficticia","laboratorio":{"hemoglobina":13},"medicamentos":[{"medicamento":"Medicamento ficticio"}],"proxima_cita_fecha":"%s"}
                """;
        puente.guardarConsulta(base.formatted(1,ayer));
        puente.guardarConsulta(base.formatted(1,hoy));
        puente.guardarConsulta(base.formatted(2,hoy));
        puente.registrarInasistencia(1,ayer,"",true);
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("expedientes.db"));var sql=db.prepareStatement("INSERT INTO asistencias(consulta_id,fecha,hora) VALUES(2,?,'')")){
            sql.setString(1,hoy);sql.executeUpdate();
        }
        String consultas=puente.listarConsultas(1);
        String otroPaciente=puente.obtenerPaciente(2);
        String otrasConsultas=puente.listarConsultas(2);
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("expedientes.db"));var sql=db.createStatement()){
            sql.execute("CREATE TRIGGER impedir_borrado BEFORE DELETE ON pacientes BEGIN SELECT RAISE(ABORT,'Prueba de fallo'); END");
        }
        assertTrue(puente.eliminarPaciente(1).contains("error"));
        assertEquals(consultas,puente.listarConsultas(1));
        assertTrue(puente.obtenerPaciente(1).contains("Paciente ficticio a eliminar"));
        assertEquals(1,JsonParser.parseString(puente.inasistenciasPaciente(1)).getAsJsonArray().size());
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("expedientes.db"));var sql=db.createStatement()){
            try(var registro=sql.executeQuery("SELECT count(*) FROM asistencias")){registro.next();assertEquals(1,registro.getInt(1));}
            sql.execute("DROP TRIGGER impedir_borrado");
        }
        assertFalse(puente.eliminarPaciente(1).contains("error"));
        var reabierto=new Puente(dir);
        assertTrue(reabierto.obtenerPaciente(1).contains("error"));
        assertEquals("[]",reabierto.listarConsultas(1));
        assertEquals("[]",reabierto.inasistenciasPaciente(1));
        assertEquals(otroPaciente,reabierto.obtenerPaciente(2));
        assertEquals(otrasConsultas,reabierto.listarConsultas(2));
        try(var db=DriverManager.getConnection("jdbc:sqlite:"+dir.resolve("expedientes.db"));var sql=db.createStatement()){
            for(String tabla:new String[]{"pacientes","consultas","examenes_lab","medicamentos_consulta"}){
                try(var registros=sql.executeQuery("SELECT count(*) FROM "+tabla)){registros.next();assertEquals(1,registros.getInt(1),tabla);}
            }
            for(String tabla:new String[]{"inasistencias","asistencias"}){
                try(var registros=sql.executeQuery("SELECT count(*) FROM "+tabla)){registros.next();assertEquals(0,registros.getInt(1),tabla);}
            }
            try(var claves=sql.executeQuery("PRAGMA foreign_key_check")){assertFalse(claves.next());}
        }
        assertTrue(reabierto.eliminarPaciente(1).contains("error"));
        assertEquals(otroPaciente,reabierto.obtenerPaciente(2));
    }
}

