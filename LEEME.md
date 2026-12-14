# Consultorio Médico Fe y Vida

Ejecutar `iniciar.cmd` con Java 21 instalado, o usar `mvnw.cmd javafx:run` con JAVA_HOME configurado. Maven descarga las dependencias durante la primera compilación; la aplicación funciona localmente sin internet.

Buscar un paciente y pulsar su nombre abre su historial en línea de tiempo. «Nuevo paciente» crea el expediente; «Nueva consulta» agrega la atención al paciente seleccionado.

La base `expedientes.db` se crea en la carpeta de trabajo. Se puede fijar la carpeta con `-Dexpedientes.dir=...`; debe tener permisos de escritura. Los respaldos diarios y manuales se crean en `respaldos`; `-Dexpedientes.respaldos=...` permite elegir una carpeta sincronizada o una unidad USB. Un respaldo solo queda marcado como realizado si termina correctamente.

Las pantallas de agenda y reportes permanecen pendientes de diseño, como indica la especificación. El inicio sí muestra las citas de hoy.

Verificación: `mvnw.cmd test`. Las pruebas usan una base temporal y pacientes ficticios.
