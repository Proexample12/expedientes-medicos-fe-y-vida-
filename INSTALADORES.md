# Instaladores de FeVida

La versión más reciente es **1.0.3**. Los instaladores originales y el código de cada versión se conservan en las publicaciones de GitHub.

| Versión | Instalador Windows | Código fuente | Cambios principales |
| --- | --- | --- | --- |
| 1.0.3 | [Descargar MSI](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.3/FeVida-Instalador-1.0.3.msi) | [Descargar ZIP](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.3/FeVida-Codigo-1.0.3.zip) | Alergias y APP debajo de signos vitales; impresión adaptable a una página A4. |
| 1.0.2 | [Descargar MSI](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.2/FeVida-Instalador-1.0.2.msi) | [Descargar ZIP](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.2/FeVida-Codigo-1.0.2.zip) | APP, glóbulos rojos y recuperación de borradores automáticos. |
| 1.0.1 | [Descargar MSI](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.1/FeVida-Instalador-1.0.1.msi) | [Código recuperado ZIP](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.1/FeVida-Codigo-Recuperado-1.0.1.zip) | Tamaño inicial de ventana adaptado a la pantalla. |
| 1.0.0 | [Descargar MSI](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.0/FeVida-Instalador-1.0.0.msi) | [Código recuperado ZIP](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases/download/v1.0.0/FeVida-Codigo-Recuperado-1.0.0.zip) | Versión inicial de escritorio con pacientes, consultas, agenda, impresión y respaldo. |

[Ver todas las publicaciones](https://github.com/Proexample12/expedientes-medicos-fe-y-vida-/releases).

## Instalar o actualizar

Cerrar FeVida, ejecutar el MSI más reciente con el mismo usuario de Windows y conservar la carpeta de instalación existente. El instalador incluye Java. Los datos de pacientes se crean y conservan en la computadora; no están incluidos en estos archivos de descarga.

## Verificar una descarga

Cada publicación contiene `SHA256SUMS.txt` con la huella del instalador y del ZIP de código. El archivo [SHA256SUMS.txt](SHA256SUMS.txt) de la rama principal reúne las cuatro versiones. En PowerShell puede comprobar una descarga con

```powershell
Get-FileHash .\FeVida-Instalador-1.0.3.msi -Algorithm SHA256
```

Las huellas de los archivos subidos se compararon con las calculadas por GitHub. Los MSI son los instaladores originales conservados, sin recompilarlos. El código de 1.0.0 y 1.0.1 fue recuperado y sus instrucciones Java se compararon con las de los programas originales. Las etiquetas de Git corresponden al código de cada versión.
