package com.fevida.expedientes;

import com.google.gson.*;
import java.sql.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public class Puente {
    private final Gson gson=new Gson();
    private final Path archivo;
    Path carpetaAlmacenamiento() { return archivo.toAbsolutePath().getParent(); }
    private java.util.function.Supplier<String> impresion;

    void configurarImpresion(java.util.function.Supplier<String> impresion) {
        this.impresion = impresion;
    }

    public String imprimirHoja() {
        return respuesta(() -> Map.of("mensaje", impresion == null
                ? "La impresión está disponible al abrir la aplicación de escritorio."
                : impresion.get()));
    }
    private static final String[] CAMPOS={"paciente_id","fecha","hora","peso","talla","imc","pa","fc","fr","temperatura","spo2","motivo","diagnostico","indicaciones","otros_examenes","proxima_cita_fecha","proxima_cita_hora","edad","peso_unidad","peso_registrado"};
    public Puente() throws Exception { this(carpetaDatos()); }

    private static Path carpetaDatos() {
        String configurada=System.getProperty("expedientes.dir");
        if(configurada!=null) return Path.of(configurada);
        if(Boolean.getBoolean("expedientes.instalada")) {
            String local=System.getenv("LOCALAPPDATA");
            Path base=local==null?Path.of(System.getProperty("user.home"),"AppData","Local"):Path.of(local);
            return base.resolve("FeVidaDatos");
        }
        return Path.of(System.getProperty("user.dir"));
    }
    public Puente(Path carpeta) throws Exception {
        Files.createDirectories(carpeta); archivo=carpeta.resolve("expedientes.db");
        respaldarAntesDeActualizar();
        try(var c=conexion();var s=c.createStatement()){
            s.execute("CREATE TABLE IF NOT EXISTS pacientes(id INTEGER PRIMARY KEY AUTOINCREMENT,nombre TEXT NOT NULL,fecha_nacimiento TEXT,telefono TEXT,direccion TEXT,alergias TEXT,creado TEXT DEFAULT (datetime('now','localtime')))");
            s.execute("CREATE TABLE IF NOT EXISTS consultas(id INTEGER PRIMARY KEY AUTOINCREMENT,paciente_id INTEGER NOT NULL REFERENCES pacientes(id),fecha TEXT NOT NULL,hora TEXT,peso REAL,talla REAL,imc REAL,pa TEXT,fc INTEGER,fr INTEGER,temperatura REAL,spo2 INTEGER,motivo TEXT,diagnostico TEXT,indicaciones TEXT,otros_examenes TEXT,proxima_cita_fecha TEXT,proxima_cita_hora TEXT)");
            s.execute("CREATE TABLE IF NOT EXISTS examenes_lab(id INTEGER PRIMARY KEY,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,glob_blancos REAL,neutrofilos REAL,linfocitos REAL,eosinofilos REAL,hemoglobina REAL,hematocrito REAL,plaquetas REAL)");
            s.execute("CREATE TABLE IF NOT EXISTS medicamentos_consulta(id INTEGER PRIMARY KEY,consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,orden INTEGER NOT NULL,medicamento TEXT NOT NULL,dosis TEXT,frecuencia TEXT,duracion TEXT)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_consultas_paciente ON consultas(paciente_id,fecha DESC)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_pacientes_nombre ON pacientes(nombre)");
            c.setAutoCommit(false);
            agregarColumna(c, "pacientes", "edad", "INTEGER");
            agregarColumna(c, "pacientes", "app", "TEXT");
            agregarColumna(c, "examenes_lab", "glob_rojos", "REAL");
            s.execute("""
                    CREATE TABLE IF NOT EXISTS borradores (
                        clave TEXT PRIMARY KEY,
                        tipo TEXT NOT NULL,
                        paciente_id INTEGER REFERENCES pacientes(id) ON DELETE CASCADE,
                        consulta_id INTEGER REFERENCES consultas(id) ON DELETE CASCADE,
                        contenido TEXT NOT NULL,
                        actualizado TEXT NOT NULL
                    )
                    """);
            agregarColumna(c, "consultas", "edad", "INTEGER");
            agregarColumna(c, "consultas", "peso_unidad", "TEXT DEFAULT 'kg'");
            agregarColumna(c, "consultas", "peso_registrado", "REAL");
            agregarColumna(c, "consultas", "proxima_cita_fecha", "TEXT");
            agregarColumna(c, "consultas", "proxima_cita_hora", "TEXT");
            s.execute("""
                    CREATE TABLE IF NOT EXISTS inasistencias (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,
                        fecha TEXT NOT NULL,
                        hora TEXT NOT NULL DEFAULT '',
                        registrado TEXT NOT NULL DEFAULT (datetime('now','localtime')),
                        UNIQUE(consulta_id,fecha,hora)
                    )
                    """);
            s.execute("CREATE INDEX IF NOT EXISTS idx_consultas_cita ON consultas(proxima_cita_fecha)");
            s.execute("""
                    CREATE TABLE IF NOT EXISTS asistencias (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        consulta_id INTEGER NOT NULL REFERENCES consultas(id) ON DELETE CASCADE,
                        fecha TEXT NOT NULL,
                        hora TEXT NOT NULL DEFAULT '',
                        UNIQUE(consulta_id,fecha,hora)
                    )
                    """);
            agregarColumna(c,"inasistencias","origen","TEXT NOT NULL DEFAULT 'manual'");
            actualizarInasistenciasAutomaticas(c);
            c.commit();
        }
    }
    private void respaldarAntesDeActualizar() throws Exception {
        if (!Files.exists(archivo) || Files.size(archivo) == 0) return;
        try (var c = conexion()) {
            if (query(c, "SELECT name FROM sqlite_master WHERE type='table' AND name='pacientes'").isEmpty()) return;
            if (existeColumna(c, "pacientes", "app") && existeColumna(c, "examenes_lab", "glob_rojos")
                    && !query(c, "SELECT name FROM sqlite_master WHERE type='table' AND name='borradores'").isEmpty()) return;
            Path carpeta = carpetaRespaldo();
            Files.createDirectories(carpeta);
            Path copia = carpeta.resolve("antes-actualizacion-1.0.2-" + LocalDate.now() + "-" + UUID.randomUUID() + ".db");
            try (var respaldo = c.prepareStatement("VACUUM INTO ?")) {
                respaldo.setString(1, copia.toAbsolutePath().toString());
                respaldo.execute();
            }
            try (var verificacion = DriverManager.getConnection("jdbc:sqlite:" + copia.toAbsolutePath());
                 var sentencia = verificacion.createStatement();
                 var resultado = sentencia.executeQuery("PRAGMA quick_check")) {
                if (!resultado.next() || !"ok".equals(resultado.getString(1))) {
                    throw new SQLException("No se pudo verificar el respaldo previo a la actualización.");
                }
            }
        }
    }

    private boolean existeColumna(Connection c, String tabla, String campo) throws SQLException {
        try (var info = c.prepareStatement("SELECT 1 FROM pragma_table_info(?) WHERE name = ?")) {
            info.setString(1, tabla);
            info.setString(2, campo);
            try (var resultado = info.executeQuery()) {
                return resultado.next();
            }
        }
    }

    private void agregarColumna(Connection c, String tabla, String campo, String tipo) throws SQLException {
        if (existeColumna(c, tabla, campo)) return;
        try (var sentencia = c.createStatement()) {
            sentencia.execute("ALTER TABLE " + tabla + " ADD COLUMN " + campo + " " + tipo);
        }
    }

    private void validarEdad(JsonObject datos) {
        var edad = datos.get("edad");
        if (edad == null || edad.isJsonNull()) return;
        int anos = edad.getAsBigDecimal().intValueExact();
        if (anos < 0 || anos > 130) throw new IllegalArgumentException();
        datos.addProperty("edad", anos);
    }

    private Connection conexion() throws SQLException {var c=DriverManager.getConnection("jdbc:sqlite:"+archivo);try(var s=c.createStatement()){s.execute("PRAGMA foreign_keys=ON");}return c;}
    private JsonArray query(Connection c,String sql,Object... args) throws SQLException {
        try(var p=c.prepareStatement(sql)){for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);try(var r=p.executeQuery()){JsonArray a=new JsonArray();while(r.next()){JsonObject o=new JsonObject();for(int i=1;i<=r.getMetaData().getColumnCount();i++)o.add(r.getMetaData().getColumnLabel(i),gson.toJsonTree(r.getObject(i)));a.add(o);}return a;}}
    }
    private interface Trabajo {Object run() throws Exception;}
    private String respuesta(Trabajo t){try{return gson.toJson(t.run());}catch(Exception e){return "{\"error\":\"No se pudo completar la operación. Revise los datos y la carpeta de almacenamiento.\"}";}}
    public String buscarPacientes(String texto){return respuesta(()->{try(var c=conexion()){return query(c,"SELECT p.*, (SELECT MAX(fecha) FROM consultas WHERE paciente_id=p.id) ultima FROM pacientes p WHERE instr(lower(nombre),lower(?))>0 ORDER BY id DESC LIMIT 50",texto);}});}

    public String paginaPacientes(String texto, int pagina) {
        return respuesta(() -> {
            try (var c = conexion()) {
                c.setAutoCommit(false);
                int total = query(c, "SELECT count(*) total FROM pacientes WHERE instr(lower(nombre),lower(?))>0",
                        texto).get(0).getAsJsonObject().get("total").getAsInt();
                int actual = Math.max(0, Math.min(pagina, Math.max(0, (total - 1) / 50)));
                var pacientes = query(c, """
                        SELECT p.*, (SELECT MAX(fecha) FROM consultas WHERE paciente_id=p.id) ultima
                        FROM pacientes p WHERE instr(lower(nombre),lower(?))>0
                        ORDER BY id DESC LIMIT 50 OFFSET ?
                        """, texto, actual * 50);
                c.commit();
                return Map.of("pacientes", pacientes, "total", total, "pagina", actual);
            }
        });
    }

    public String obtenerPaciente(int id){return respuesta(()->{try(var c=conexion()){var a=query(c,"SELECT * FROM pacientes WHERE id=?",id);if(a.isEmpty())throw new IllegalArgumentException();return a.get(0);}});}
    private long insertar(Connection c,String tabla,String[] campos,JsonObject o) throws SQLException {
        try(var p=c.prepareStatement("INSERT INTO "+tabla+"("+String.join(",",campos)+") VALUES ("+String.join(",",Collections.nCopies(campos.length,"?"))+")")){
            for(int i=0;i<campos.length;i++){var v=o.get(campos[i]);p.setObject(i+1,v==null||v.isJsonNull()?null:v.getAsString());}p.executeUpdate();
        }try(var s=c.createStatement();var r=s.executeQuery("SELECT last_insert_rowid()")){r.next();return r.getLong(1);}
    }
    public String crearPaciente(String json) {
        return respuesta(() -> {
            var datos = JsonParser.parseString(json).getAsJsonObject();
            if (!datos.has("nombre") || datos.get("nombre").getAsString().isBlank()) throw new IllegalArgumentException();
            validarEdad(datos);
            try (var c = conexion()) {
                c.setAutoCommit(false);
                try {
                    long id = insertar(c, "pacientes", new String[]{"nombre","fecha_nacimiento","edad","telefono","direccion","alergias","app"}, datos);
                    borrarBorrador(c, "paciente", 0, 0);
                    var paciente = query(c, "SELECT * FROM pacientes WHERE id=?", id).get(0);
                    c.commit();
                    return paciente;
                } catch (Exception error) { c.rollback(); throw error; }
            }
        });
    }

    private String claveBorrador(String tipo, int pacienteId, int consultaId) {
        if (!Set.of("paciente", "consulta").contains(tipo) || pacienteId < 0 || consultaId < 0
                || (tipo.equals("consulta") && pacienteId == 0) || (tipo.equals("paciente") && consultaId != 0)) {
            throw new IllegalArgumentException();
        }
        return tipo + ":" + pacienteId + ":" + consultaId;
    }

    private void validarDestinoBorrador(Connection c, String tipo, int pacienteId, int consultaId) throws SQLException {
        claveBorrador(tipo, pacienteId, consultaId);
        if (pacienteId > 0 && query(c, "SELECT id FROM pacientes WHERE id=?", pacienteId).isEmpty()) throw new IllegalArgumentException();
        if (consultaId > 0 && query(c, "SELECT id FROM consultas WHERE id=? AND paciente_id=?", consultaId, pacienteId).isEmpty()) throw new IllegalArgumentException();
    }

    private void borrarBorrador(Connection c, String tipo, int pacienteId, int consultaId) throws SQLException {
        try (var s = c.prepareStatement("DELETE FROM borradores WHERE clave=?")) {
            s.setString(1, claveBorrador(tipo, pacienteId, consultaId));
            s.executeUpdate();
        }
    }

    public String guardarBorrador(String tipo, int pacienteId, int consultaId, String contenido) {
        return respuesta(() -> {
            var datos = JsonParser.parseString(contenido).getAsJsonObject();
            if (!datos.has("campos") || !datos.get("campos").isJsonObject()) throw new IllegalArgumentException();
            try (var c = conexion()) {
                validarDestinoBorrador(c, tipo, pacienteId, consultaId);
                String actualizado = LocalDateTime.now().toString();
                try (var s = c.prepareStatement("""
                        INSERT INTO borradores(clave,tipo,paciente_id,consulta_id,contenido,actualizado) VALUES(?,?,?,?,?,?)
                        ON CONFLICT(clave) DO UPDATE SET contenido=excluded.contenido,actualizado=excluded.actualizado
                        """)) {
                    s.setString(1, claveBorrador(tipo, pacienteId, consultaId));
                    s.setString(2, tipo);
                    s.setObject(3, pacienteId == 0 ? null : pacienteId);
                    s.setObject(4, consultaId == 0 ? null : consultaId);
                    s.setString(5, contenido);
                    s.setString(6, actualizado);
                    s.executeUpdate();
                }
                return Map.of("actualizado", actualizado);
            }
        });
    }

    public String obtenerBorrador(String tipo, int pacienteId, int consultaId) {
        return respuesta(() -> {
            try (var c = conexion()) {
                var filas = query(c, "SELECT * FROM borradores WHERE clave=?", claveBorrador(tipo, pacienteId, consultaId));
                return filas.isEmpty() ? JsonNull.INSTANCE : filas.get(0);
            }
        });
    }

    public String listarBorradores() {
        return respuesta(() -> {
            try (var c = conexion()) {
                return query(c, "SELECT b.*,p.nombre FROM borradores b LEFT JOIN pacientes p ON p.id=b.paciente_id ORDER BY b.actualizado DESC,b.clave");
            }
        });
    }

    public String eliminarBorrador(String tipo, int pacienteId, int consultaId) {
        return respuesta(() -> {
            try (var c = conexion()) { borrarBorrador(c, tipo, pacienteId, consultaId); }
            return Map.of("mensaje", "Borrador descartado.");
        });
    }

    public String eliminarPaciente(int pacienteId) {
        return respuesta(() -> {
            try (var c=conexion()) {
                c.setAutoCommit(false);
                try {
                    if (query(c,"SELECT id FROM pacientes WHERE id=?",pacienteId).isEmpty()) throw new IllegalArgumentException();
                    for (String tabla : new String[]{"examenes_lab","medicamentos_consulta","inasistencias","asistencias"}) {
                        try (var eliminar=c.prepareStatement("DELETE FROM " + tabla + " WHERE consulta_id IN (SELECT id FROM consultas WHERE paciente_id=?)")) {
                            eliminar.setInt(1,pacienteId);
                            eliminar.executeUpdate();
                        }
                    }
                    try (var consultas=c.prepareStatement("DELETE FROM consultas WHERE paciente_id=?");
                         var paciente=c.prepareStatement("DELETE FROM pacientes WHERE id=?")) {
                        consultas.setInt(1,pacienteId);
                        consultas.executeUpdate();
                        paciente.setInt(1,pacienteId);
                        if (paciente.executeUpdate()!=1) throw new IllegalArgumentException();
                    }
                    c.commit();
                    return Map.of("mensaje","Paciente y expediente eliminados.");
                } catch (Exception error) { c.rollback(); throw error; }
            }
        });
    }

    public String actualizarPaciente(int id, String json) {
        return respuesta(() -> {
            var datos = JsonParser.parseString(json).getAsJsonObject();
            if (datos.has("nombre")) {
                if (datos.get("nombre").isJsonNull() || datos.get("nombre").getAsString().isBlank()) {
                    throw new IllegalArgumentException();
                }
                datos.addProperty("nombre", datos.get("nombre").getAsString().trim());
            }
            validarEdad(datos);
            var campos = new ArrayList<String>();
            for (String campo : new String[]{"nombre", "edad", "telefono", "direccion", "alergias", "app"}) {
                if (datos.has(campo)) campos.add(campo);
            }
            if (campos.isEmpty()) throw new IllegalArgumentException();
            String cambios = String.join(",", campos.stream().map(campo -> campo + "=?").toList());
            if (datos.has("edad")) cambios += ",fecha_nacimiento=NULL";
            try (var c = conexion(); var sentencia = c.prepareStatement("UPDATE pacientes SET " + cambios + " WHERE id=?")) {
                c.setAutoCommit(false);
                try {
                int posicion = 1;
                for (String campo : campos) {
                    var valor = datos.get(campo);
                    sentencia.setObject(posicion++, valor.isJsonNull() ? null : valor.getAsString());
                }
                sentencia.setInt(posicion, id);
                if (sentencia.executeUpdate() != 1) throw new IllegalArgumentException();
                borrarBorrador(c, "paciente", id, 0);
                var paciente = query(c, "SELECT * FROM pacientes WHERE id=?", id).get(0);
                c.commit();
                return paciente;
                } catch (Exception error) { c.rollback(); throw error; }
            }
        });
    }

    public String guardarConsulta(String json) { return guardarConsulta(json, null); }

    public String actualizarConsulta(int consultaId, String json) { return guardarConsulta(json, consultaId); }

    private String guardarConsulta(String json, Integer consultaId){return respuesta(()->{
        var o=JsonParser.parseString(json).getAsJsonObject();LocalDate.parse(o.get("fecha").getAsString());
        for(String k:new String[]{"peso","talla"})if(o.has(k)&&!o.get(k).isJsonNull()&&(!(o.get(k).getAsDouble()>0)||!Double.isFinite(o.get(k).getAsDouble())))throw new IllegalArgumentException();
        validarEdad(o);
        o.remove("peso_registrado");
        var unidad = o.get("peso_unidad");
        String unidadCapturada = unidad == null || unidad.isJsonNull() ? "kg" : unidad.getAsString();
        if (!Set.of("kg", "lb").contains(unidadCapturada)) throw new IllegalArgumentException();
        if (o.has("peso") && !o.get("peso").isJsonNull()) {
            double peso = o.get("peso").getAsDouble();
            o.addProperty("peso_registrado", peso);
            o.addProperty("peso_unidad", unidadCapturada);
            if ("lb".equals(unidadCapturada)) o.addProperty("peso", peso * 0.45359237);
        } else {
            o.remove("peso_unidad");
        }
        o.remove("imc");if(o.has("peso")&&!o.get("peso").isJsonNull()&&o.has("talla")&&!o.get("talla").isJsonNull())o.addProperty("imc",Math.round(o.get("peso").getAsDouble()/Math.pow(o.get("talla").getAsDouble(),2)*10)/10.0);
        try(var c=conexion()){c.setAutoCommit(false);try{
            actualizarInasistenciasAutomaticas(c);
            long id;
            if (consultaId == null) {
                id = insertar(c, "consultas", CAMPOS, o);
            } else {
                id = consultaId;
                String cambios = String.join(",", Arrays.stream(CAMPOS).map(campo -> campo + "=?").toList());
                try (var actualizar = c.prepareStatement("UPDATE consultas SET " + cambios + " WHERE id=? AND paciente_id=?")) {
                    int posicion = 1;
                    for (String campo : CAMPOS) {
                        var valor = o.get(campo);
                        actualizar.setObject(posicion++, valor == null || valor.isJsonNull() ? null : valor.getAsString());
                    }
                    actualizar.setInt(posicion++, consultaId);
                    actualizar.setInt(posicion, o.get("paciente_id").getAsInt());
                    if (actualizar.executeUpdate() != 1) throw new IllegalArgumentException();
                }
                for (String tabla : new String[]{"examenes_lab", "medicamentos_consulta"}) {
                    try (var eliminar = c.prepareStatement("DELETE FROM " + tabla + " WHERE consulta_id=?")) {
                        eliminar.setLong(1, id);
                        eliminar.executeUpdate();
                    }
                }
            }
            if(o.has("laboratorio")){var lab=o.getAsJsonObject("laboratorio");lab.addProperty("consulta_id",id);insertar(c,"examenes_lab",new String[]{"consulta_id","glob_rojos","glob_blancos","neutrofilos","linfocitos","eosinofilos","hemoglobina","hematocrito","plaquetas"},lab);}
            if(o.has("medicamentos")){int n=0;for(var m:o.getAsJsonArray("medicamentos")){var med=m.getAsJsonObject();if(med.get("medicamento").getAsString().isBlank())throw new IllegalArgumentException();med.addProperty("consulta_id",id);med.addProperty("orden",++n);insertar(c,"medicamentos_consulta",new String[]{"consulta_id","orden","medicamento","dosis","frecuencia","duracion"},med);}}
            if (!LocalDate.parse(o.get("fecha").getAsString()).isAfter(LocalDate.now())) {
                try (var limpiar = c.prepareStatement("DELETE FROM inasistencias WHERE fecha=? AND consulta_id<>? AND consulta_id IN (SELECT id FROM consultas WHERE paciente_id=?)")) {
                    limpiar.setString(1,o.get("fecha").getAsString());
                    limpiar.setLong(2,id);
                    limpiar.setInt(3,o.get("paciente_id").getAsInt());
                    limpiar.executeUpdate();
                }
            }
            borrarBorrador(c, "consulta", o.get("paciente_id").getAsInt(), consultaId == null ? 0 : consultaId);
            c.commit();return Map.of("id",id);
        }catch(Exception e){c.rollback();throw e;}}
    });}
    public String actualizarExamenes(int consultaId, String json) {
        return respuesta(() -> {
            var datos = JsonParser.parseString(json).getAsJsonObject();
            var laboratorio = datos.getAsJsonObject("laboratorio");
            for (String campo : new String[]{"glob_rojos", "glob_blancos", "neutrofilos", "linfocitos", "eosinofilos", "hemoglobina", "hematocrito", "plaquetas"}) {
                var valor = laboratorio.get(campo);
                if (valor == null || valor.isJsonNull()) continue;
                double numero = valor.getAsDouble();
                if (!Double.isFinite(numero) || numero < 0) throw new IllegalArgumentException();
                if (Set.of("neutrofilos", "linfocitos", "eosinofilos", "hematocrito").contains(campo) && numero > 100) throw new IllegalArgumentException();
            }
            try (var c = conexion()) {
                c.setAutoCommit(false);
                try {
                    try (var consulta = c.prepareStatement("UPDATE consultas SET otros_examenes=? WHERE id=?")) {
                        var otros = datos.get("otros_examenes");
                        consulta.setString(1, otros == null || otros.isJsonNull() ? null : otros.getAsString());
                        consulta.setInt(2, consultaId);
                        if (consulta.executeUpdate() != 1) throw new IllegalArgumentException();
                    }
                    try (var eliminar = c.prepareStatement("DELETE FROM examenes_lab WHERE consulta_id=?")) {
                        eliminar.setInt(1, consultaId);
                        eliminar.executeUpdate();
                    }
                    laboratorio.addProperty("consulta_id", consultaId);
                    insertar(c, "examenes_lab", new String[]{"consulta_id", "glob_rojos", "glob_blancos", "neutrofilos", "linfocitos", "eosinofilos", "hemoglobina", "hematocrito", "plaquetas"}, laboratorio);
                    c.commit();
                    return Map.of("id", consultaId);
                } catch (Exception error) {
                    c.rollback();
                    throw error;
                }
            }
        });
    }

    public String listarConsultas(int pacienteId){return respuesta(()->{try(var c=conexion()){var a=query(c,"SELECT * FROM consultas WHERE paciente_id=? ORDER BY fecha DESC,hora DESC,id DESC",pacienteId);for(var v:a){var o=v.getAsJsonObject();int id=o.get("id").getAsInt();o.add("laboratorio",query(c,"SELECT * FROM examenes_lab WHERE consulta_id=?",id));o.add("medicamentos",query(c,"SELECT * FROM medicamentos_consulta WHERE consulta_id=? ORDER BY orden",id));}return a;}});}
    public String resumenInicio(){return respuesta(()->{try(var c=conexion()){var o=new JsonObject();o.add("totales",query(c,"SELECT (SELECT count(*) FROM pacientes) pacientes,(SELECT count(*) FROM consultas WHERE fecha=date('now','localtime')) hoy,(SELECT count(*) FROM consultas WHERE fecha BETWEEN ? AND ?) semana",LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString(),LocalDate.now().toString()).get(0));o.add("agenda",query(c,"SELECT p.nombre,c.proxima_cita_hora hora,c.motivo FROM consultas c JOIN pacientes p ON p.id=c.paciente_id WHERE proxima_cita_fecha=date('now','localtime') ORDER BY hora"));return o;}});}
    public String agenda(String fecha) {
        return respuesta(() -> {
            LocalDate dia = LocalDate.parse(fecha);
            try (var c = conexion()) {
                return query(c, """
                        SELECT p.id paciente_id, p.nombre, c.id consulta_id, c.proxima_cita_hora hora
                        FROM consultas c JOIN pacientes p ON p.id = c.paciente_id
                        WHERE c.proxima_cita_fecha = ?
                        ORDER BY c.proxima_cita_hora IS NULL, c.proxima_cita_hora, p.nombre, c.id
                        """, dia.toString());
            }
        });
    }



    private void actualizarInasistenciasAutomaticas(Connection c) throws SQLException {
        try (var insertar=c.prepareStatement("""
                INSERT INTO inasistencias(consulta_id,fecha,hora,origen)
                SELECT cita.id,cita.proxima_cita_fecha,COALESCE(cita.proxima_cita_hora,''),'automatica'
                FROM consultas cita WHERE cita.proxima_cita_fecha<?
                AND NOT EXISTS(SELECT 1 FROM consultas atencion WHERE atencion.paciente_id=cita.paciente_id
                               AND atencion.fecha=cita.proxima_cita_fecha AND atencion.id<>cita.id)
                ON CONFLICT(consulta_id,fecha,hora) DO NOTHING
                """)) {
            insertar.setString(1,LocalDate.now().toString());
            insertar.executeUpdate();
        }
    }

    public String agendaMes(String mes) {
        return respuesta(() -> {
            YearMonth periodo = YearMonth.parse(mes);
            try (var c = conexion()) {
                actualizarInasistenciasAutomaticas(c);
                return query(c, """
                        SELECT p.id paciente_id,p.nombre,c.id consulta_id,c.proxima_cita_fecha fecha,
                               c.proxima_cita_hora hora,i.origen origen_inasistencia,
                               (SELECT atencion.id FROM consultas atencion WHERE atencion.paciente_id=c.paciente_id
                                AND atencion.fecha=c.proxima_cita_fecha AND atencion.id<>c.id LIMIT 1) atencion_id,
                               CASE WHEN c.proxima_cita_fecha<=? AND EXISTS (
                                   SELECT 1 FROM consultas atencion WHERE atencion.paciente_id=c.paciente_id
                                   AND atencion.fecha=c.proxima_cita_fecha AND atencion.id<>c.id
                               ) THEN 'atendido'
                               WHEN i.id IS NOT NULL THEN 'no_se_presento'
                               WHEN c.proxima_cita_fecha<=? THEN 'pendiente_atencion'
                               ELSE 'pendiente' END estado
                        FROM consultas c JOIN pacientes p ON p.id=c.paciente_id
                        LEFT JOIN inasistencias i ON i.consulta_id=c.id AND i.fecha=c.proxima_cita_fecha
                            AND i.hora=COALESCE(c.proxima_cita_hora,'')
                        WHERE c.proxima_cita_fecha BETWEEN ? AND ?
                        ORDER BY c.proxima_cita_fecha,c.proxima_cita_hora IS NULL,c.proxima_cita_hora,p.nombre,c.id
                        """, LocalDate.now().toString(), LocalDate.now().toString(), periodo.atDay(1).toString(), periodo.atEndOfMonth().toString());
            }
        });
    }


    private void validarCita(Connection c, int consultaId, String fecha, String hora) throws SQLException {
        if (LocalDate.parse(fecha).isAfter(LocalDate.now()) || query(c,
                "SELECT id FROM consultas WHERE id=? AND proxima_cita_fecha=? AND COALESCE(proxima_cita_hora,'')=?",
                consultaId,fecha,hora).isEmpty()) throw new IllegalArgumentException();
    }

    public String registrarInasistencia(int consultaId, String fecha, String hora, boolean noSePresento) {
        return respuesta(() -> {
            LocalDate.parse(fecha);
            String horario=hora==null?"":hora;
            try (var c=conexion()) {
                c.setAutoCommit(false);
                try {
                    if (noSePresento) {
                        validarCita(c,consultaId,fecha,horario);
                        boolean atendido=!query(c, """
                                SELECT cita.id FROM consultas cita WHERE cita.id=? AND (
                                    EXISTS(SELECT 1 FROM consultas atencion WHERE atencion.paciente_id=cita.paciente_id
                                           AND atencion.fecha=? AND atencion.id<>cita.id)
                                )
                                """,consultaId,fecha).isEmpty();
                        if (atendido) throw new IllegalArgumentException();
                        try (var insertar=c.prepareStatement("INSERT INTO inasistencias(consulta_id,fecha,hora,origen) VALUES(?,?,?,'manual') ON CONFLICT(consulta_id,fecha,hora) DO UPDATE SET origen='manual'")) {
                            insertar.setInt(1,consultaId);insertar.setString(2,fecha);insertar.setString(3,horario);insertar.executeUpdate();
                        }
                    } else {
                        try (var eliminar=c.prepareStatement("DELETE FROM inasistencias WHERE consulta_id=? AND fecha=? AND hora=?")) {
                            eliminar.setInt(1,consultaId);eliminar.setString(2,fecha);eliminar.setString(3,horario);eliminar.executeUpdate();
                        }
                    }
                    c.commit();
                    return Map.of("mensaje",noSePresento?"Inasistencia registrada en el expediente.":"Marca de inasistencia corregida.");
                } catch (Exception error) { c.rollback(); throw error; }
            }
        });
    }

    public String inasistenciasPaciente(int pacienteId) {
        return respuesta(() -> {
            try (var c = conexion()) {
                actualizarInasistenciasAutomaticas(c);
                return query(c, """
                        SELECT i.* FROM inasistencias i JOIN consultas c ON c.id=i.consulta_id
                        WHERE c.paciente_id=?
                        AND NOT EXISTS(SELECT 1 FROM consultas atencion WHERE atencion.paciente_id=c.paciente_id AND atencion.fecha=i.fecha AND atencion.id<>c.id)
                        ORDER BY i.fecha DESC,i.hora DESC,i.id DESC
                        """,pacienteId);
            }
        });
    }

    public String reporteConsultas(String desde, String hasta) {
        return respuesta(() -> {
            LocalDate inicio = LocalDate.parse(desde);
            LocalDate fin = LocalDate.parse(hasta);
            if (fin.isBefore(inicio)) throw new IllegalArgumentException();
            try (var c = conexion()) {
                return query(c, """
                        SELECT p.id paciente_id, p.nombre, c.id consulta_id, c.fecha, c.hora
                        FROM consultas c JOIN pacientes p ON p.id = c.paciente_id
                        WHERE c.fecha BETWEEN ? AND ?
                        ORDER BY c.fecha DESC, c.hora DESC, c.id DESC
                        """, inicio.toString(), fin.toString());
            }
        });
    }

    private Path carpetaRespaldo() {
        return Path.of(System.getProperty("expedientes.respaldos",
                archivo.toAbsolutePath().getParent().resolve("respaldos").toString())).normalize();
    }

    public String estadoRespaldo() {
        return respuesta(() -> {
            Path marca = archivo.resolveSibling("ultimo-respaldo.txt");
            return Map.of("carpeta", carpetaRespaldo().toAbsolutePath().toString(),
                    "fecha", Files.exists(marca) ? Files.readString(marca).trim() : "");
        });
    }

    public String respaldar(){return respuesta(()->{Path dir=carpetaRespaldo();Files.createDirectories(dir);Path destino=dir.resolve("expedientes-"+LocalDate.now()+"-"+System.currentTimeMillis()+".db");try(var c=conexion();var p=c.prepareStatement("VACUUM INTO ?")){p.setString(1,destino.toString());p.execute();}Files.writeString(archivo.resolveSibling("ultimo-respaldo.txt"),LocalDate.now().toString());return Map.of("mensaje","Respaldo creado en "+destino);});}
    public void respaldoDiario(){try{Path marca=archivo.resolveSibling("ultimo-respaldo.txt");if(!Files.exists(marca)||!Files.readString(marca).equals(LocalDate.now().toString()))respaldar();}catch(Exception ignored){}}
}
