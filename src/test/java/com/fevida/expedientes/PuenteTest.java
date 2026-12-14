package com.fevida.expedientes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import com.google.gson.*;
import static org.junit.jupiter.api.Assertions.*;
class PuenteTest {
 @TempDir Path dir;
 @Test void expedientePersistenciaYRespaldo() throws Exception {
  var p=new Puente(dir);var paciente=JsonParser.parseString(p.crearPaciente("{\"nombre\":\"Paciente Ficticio\"}")).getAsJsonObject();int id=paciente.get("id").getAsInt();
  assertFalse(p.guardarConsulta("{\"paciente_id\":"+id+",\"fecha\":\"2026-12-07\",\"peso\":60,\"talla\":1.6,\"diagnostico\":\"Ejemplo ficticio\",\"laboratorio\":{\"hemoglobina\":13},\"medicamentos\":[{\"medicamento\":\"Ejemplo\",\"dosis\":\"Ejemplo\"}]}").contains("error"));
  assertFalse(p.guardarConsulta("{\"paciente_id\":"+id+",\"fecha\":\"2026-12-06\",\"motivo\":\"Control ficticio\"}").contains("error"));
  var nuevo=new Puente(dir);var cs=JsonParser.parseString(nuevo.listarConsultas(id)).getAsJsonArray();assertEquals(2,cs.size());assertEquals(23.4,cs.get(0).getAsJsonObject().get("imc").getAsDouble());assertEquals(1,cs.get(0).getAsJsonObject().getAsJsonArray("medicamentos").size());assertTrue(nuevo.buscarPacientes("Ficticio").contains("Paciente Ficticio"));assertFalse(nuevo.respaldar().contains("error"));
 }
 @Test void revierteConsultaCompletaSiFallaMedicamento() throws Exception {
  var p=new Puente(dir);p.crearPaciente("{\"nombre\":\"Prueba Ficticia\"}");assertTrue(p.guardarConsulta("{\"paciente_id\":1,\"fecha\":\"2026-12-07\",\"medicamentos\":[{\"medicamento\":\"\"}]}").contains("error"));assertEquals("[]",p.listarConsultas(1));
 }
}
