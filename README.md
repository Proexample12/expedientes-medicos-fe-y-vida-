# Expedientes médicos Fe y Vida

Aplicación de escritorio para Windows del Consultorio Médico Fe y Vida. Usa Java 21, JavaFX WebView y SQLite. Trabaja localmente, sin conexión a internet durante la atención.

**[Descargar instalador 1.0.3 para Windows](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.3/FeVida-Instalador-1.0.3.msi)** · [Instaladores y código de todas las versiones](INSTALADORES.md).

## Versión 1.0.3

- Al llenar una consulta, las alergias y APP aparecen en un bloque destacado inmediatamente debajo de los signos vitales.
- Impresión de la consulta seleccionada en una sola página A4 vertical. Se mide el contenido completo y se elige entre dos columnas o una disposición continua con el mayor tamaño de letra que cabe. Los datos de la consulta y el laboratorio se compactan para aprovechar el papel. Las notas excepcionalmente extensas usan letra más pequeña; no se eliminan datos para ajustarlas.
- Se configura A4 en el trabajo de impresión y se evita la segunda página vacía que puede generar WebKit. El ajuste se hace sobre una copia de la hoja; al terminar se conserva la vista del expediente y su posición.
- Actualización compatible con las instalaciones anteriores, el mismo acceso directo FeVida y la misma base de datos. Esta versión no cambia su estructura y conserva el guardado automático de borradores.

## Funciones incorporadas en 1.0.2

- APP — Antecedentes patológicos personales en el formulario del paciente. Se pueden corregir desde **Editar datos del paciente**, aparecen al atenderlo y en la hoja clínica imprimible.
- Glóbulos rojos en laboratorio, tanto al crear como al modificar una consulta.
- Borradores automáticos de altas de pacientes, edición de sus datos y consultas nuevas o en modificación. Cada cambio del formulario se guarda en SQLite, incluidos medicamentos y valores incompletos. Al volver a Inicio o Pacientes aparecen los pendientes por nombre con **Continuar consulta**. Abrir de nuevo el formulario recupera lo escrito, incluso después de cerrar el proceso.
- Los borradores permanecen separados de la consulta final y no marcan asistencia. **Guardar consulta** finaliza el registro y elimina su borrador en la misma transacción. **Descartar borrador** requiere confirmación. Si el guardado automático falla, se muestra un aviso y se bloquea salir del formulario hasta conservarlo.
- Migración de la base existente. Agrega las columnas `pacientes.app`, `examenes_lab.glob_rojos` y la tabla `borradores` en una transacción. Los datos anteriores permanecen y los campos nuevos quedan vacíos hasta que la doctora los llene.
- Respaldo SQLite consistente y verificado antes de migrar. Si el respaldo falla, se detiene el inicio antes de modificar la base. Abrir nuevamente el programa no repite la migración.

## Actualizar la computadora de la doctora

1. Abrir la versión actual y crear un respaldo desde **Respaldo**. Guardar también una copia fuera de esa computadora.
2. Cerrar todas las ventanas de Fe y Vida.
3. Ejecutar `FeVida-Instalador-1.0.3.msi` con el mismo usuario de Windows y conservar la carpeta de instalación existente. No es necesario desinstalar la versión anterior.
4. Abrir Fe y Vida. Si la base aún no tiene APP, glóbulos rojos o borradores, primero se crea `antes-actualizacion-1.0.2-…db` y luego se añaden. Si ya se actualizó a 1.0.2, se usa directamente la base existente.
5. Buscar un paciente existente, revisar sus consultas y completar APP desde **Editar datos del paciente**. Los glóbulos rojos se agregan en **Modificar expediente**.

La base instalada permanece en `%LOCALAPPDATA%\FeVidaDatos\expedientes.db`. Los respaldos se guardan en `%LOCALAPPDATA%\FeVidaDatos\respaldos`, salvo que se haya configurado otra carpeta. El instalador contiene el programa y Java; no incluye ni reemplaza una base de pacientes. Se mantiene el identificador de actualización de los instaladores 1.0.0 y 1.0.1.

El acceso directo conserva el nombre **FeVida**. Para retomar lo escrito, entrar a **Pacientes → PACIENTE CON EXPEDIENTE → Continuar consulta**. También se muestran pendientes al abrir el expediente de ese paciente y en Inicio. **Volver sin terminar** conserva el borrador; no confirma cambios clínicos. El guardado automático protege lo que se escriba a partir de esta actualización; los textos que la versión anterior perdió y nunca guardó no se pueden reconstruir mediante esta función.

## Desarrollo

Configurar `JAVA_HOME` con un JDK 21 y ejecutar en Windows

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd javafx:run
```

`iniciar.cmd` inicia la aplicación desde el código. La primera compilación necesita internet para descargar Maven y dependencias. En desarrollo se usa una base local en la carpeta de trabajo. `-Dexpedientes.dir=RUTA` permite elegir otra carpeta; `-Dexpedientes.respaldos=RUTA` configura los respaldos. Las pruebas usan carpetas temporales y datos ficticios.

Los módulos incluyen menú principal, pacientes, hoja clínica con flechas para recorrer consultas, edición de pacientes y consultas, impresión, agenda mensual, asistencia según consultas guardadas, reportes y respaldo. Enter y las flechas verticales recorren los campos del formulario; Shift+Enter agrega un renglón en las notas.

## Recuperación y verificación

El 14 de diciembre de 2026 se recuperó el código Java desde los registros locales del trabajo previo y la interfaz desde el instalador 1.0.1. Antes de añadir las funciones de esta versión se verificó que las instrucciones compiladas de las tres clases Java coincidieran con las del instalador 1.0.1, y pasaron las 15 pruebas anteriores.

La versión 1.0.2 añade pruebas de migración, conservación de registros, respaldo previo, bloqueo ante errores de respaldo y persistencia/edición de los nuevos campos. La prueba de interfaz comprueba que aparezcan en la hoja imprimible.

La versión 1.0.3 comprueba la ubicación de antecedentes y el ajuste al área A4. La prueba opcional `ImpresionA4Test` usa exclusivamente **Microsoft Print to PDF** de Windows para generar consultas cortas, largas y excepcionalmente extensas, verificando una página por archivo. Se ejecuta con `mvnw.cmd -Dfevida.pruebaPdf=true test`. Los archivos de prueba quedan en `target/impresion-a4` y usan datos ficticios.

Las bases de pacientes, respaldos, archivos de navegación e instaladores se excluyen de Git. Este repositorio debe contener únicamente código, recursos y documentación.

## Generar el instalador

Con JDK 21 y WiX Toolset 3 disponibles

```powershell
$env:WIX_HOME='C:\herramientas\wix314'
.\empaquetar.ps1
```

El script compila, prueba y genera el MSI con Java incluido dentro de `target/entrega-1.0.3-…/instalador`. Mantiene el identificador de actualización de las versiones anteriores. El MSI no está firmado con un certificado de editor.
