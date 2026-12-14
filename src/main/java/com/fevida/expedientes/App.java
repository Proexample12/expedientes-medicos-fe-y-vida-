package com.fevida.expedientes;

import javafx.application.Application;
import javafx.concurrent.Worker;
import javafx.scene.Scene;
import javafx.scene.web.WebView;
import javafx.stage.Stage;
import netscape.javascript.JSObject;

public class App extends Application {
    private Puente puente;
    public void start(Stage stage) throws Exception {
        try {
            puente = new Puente();
        } catch (Exception error) {
            new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR,
                    "No se pudo abrir la base de datos o completar el respaldo previo. Revise el espacio disponible y el acceso a la carpeta FeVidaDatos. Cierre otras ventanas de Fe y Vida e intente de nuevo.").showAndWait();
            javafx.application.Platform.exit();
            return;
        }
        WebView view = new WebView();
        var engine = view.getEngine();
        stage.setOnCloseRequest(evento -> {
            try {
                if (Boolean.FALSE.equals(engine.executeScript("typeof guardarBorradorAntesDeSalir !== 'function' || guardarBorradorAntesDeSalir()"))) evento.consume();
            } catch (RuntimeException error) { evento.consume(); }
        });
        conectarAtajos(view);
        puente.configurarImpresion(() -> {
            var trabajo = javafx.print.PrinterJob.createPrinterJob();
            if (trabajo == null) return "No hay impresoras disponibles. Configure una impresora en Windows.";
            trabajo.getJobSettings().setJobName("Hoja clínica - Fe y Vida");
            configurarA4(trabajo);
            if (!trabajo.showPrintDialog(stage)) return "";
            try {
                imprimirEnA4(engine, trabajo);
                return trabajo.endJob() ? "Hoja enviada a la impresora." : "No se pudo completar la impresión. Revise la impresora.";
            } catch (RuntimeException error) {
                trabajo.cancelJob();
                return "No se pudo imprimir la hoja. Revise la impresora e intente de nuevo.";
            }
        });
        engine.setOnAlert(e -> new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION,e.getData()).showAndWait());
        engine.setConfirmHandler(message -> new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,message,javafx.scene.control.ButtonType.YES,javafx.scene.control.ButtonType.NO).showAndWait().orElse(javafx.scene.control.ButtonType.NO)==javafx.scene.control.ButtonType.YES);
        engine.getLoadWorker().stateProperty().addListener((o,a,b) -> {
            if(b==Worker.State.SUCCEEDED){ ((JSObject)engine.executeScript("window")).setMember("javaApp",puente); engine.executeScript("iniciar()"); }
        });
        var recurso = App.class.getResource("/web/vista-principal.html");
        if ("jar".equals(recurso.getProtocol())) {
            var interfaz = puente.carpetaAlmacenamiento().resolve("interfaz");
            for (String archivo : new String[]{"vista-principal.html", "nueva-consulta.html", "comun.js", "principal.js", "consulta.js", "estilos.css", "assets/logo-consultorio.jpg"}) {
                var destino = interfaz.resolve(archivo);
                java.nio.file.Files.createDirectories(destino.getParent());
                try (var entrada = App.class.getResourceAsStream("/web/" + archivo)) {
                    java.nio.file.Files.copy(entrada, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            engine.setUserDataDirectory(puente.carpetaAlmacenamiento().resolve("navegador").toFile());
            engine.load(interfaz.resolve("vista-principal.html").toUri().toString());
        } else {
            engine.load(recurso.toExternalForm());
        }
        stage.setTitle("Consultorio Médico Fe y Vida");
        stage.setScene(new Scene(view));
        var limites = limitesIniciales(javafx.stage.Screen.getPrimary().getVisualBounds());
        stage.setWidth(limites.getWidth());
        stage.setHeight(limites.getHeight());
        stage.setX(limites.getMinX());
        stage.setY(limites.getMinY());
        stage.show();
        puente.respaldoDiario();
    }
    static void configurarA4(javafx.print.PrinterJob trabajo) {
        var pagina = trabajo.getPrinter().createPageLayout(javafx.print.Paper.A4,
                javafx.print.PageOrientation.PORTRAIT, 28.35, 28.35, 28.35, 28.35);
        trabajo.getJobSettings().setPageLayout(pagina);
    }

    static void imprimirEnA4(javafx.scene.web.WebEngine motor, javafx.print.PrinterJob trabajo) {
        // Volver a aplicar A4 si el diálogo cambió de impresora o tamaño de papel.
        configurarA4(trabajo);
        var pagina = trabajo.getJobSettings().getPageLayout();
        try {
            // El controlador usa puntos (72/pulgada); el DOM mide píxeles CSS (96/pulgada).
            motor.executeScript("prepararImpresion(" + pagina.getPrintableWidth() * 96 / 72 + "," + pagina.getPrintableHeight() * 96 / 72 + ")");
            // Toda la consulta ya cabe en la primera página. WebKit puede agregar otra vacía
            // al convertir píxeles a puntos; el rango evita enviar esa página adicional.
            trabajo.getJobSettings().setPageRanges(new javafx.print.PageRange(1, 1));
            motor.print(trabajo);
        } finally {
            motor.executeScript("limpiarImpresion()");
        }
    }
    static javafx.geometry.Rectangle2D limitesIniciales(javafx.geometry.Rectangle2D pantalla) {
        double ancho = Math.min(1100, pantalla.getWidth() * 0.92);
        double alto = Math.min(760, pantalla.getHeight() * 0.88);
        return new javafx.geometry.Rectangle2D(
                pantalla.getMinX() + (pantalla.getWidth() - ancho) / 2,
                pantalla.getMinY() + (pantalla.getHeight() - alto) / 2,
                ancho, alto);
    }
    static void conectarAtajos(WebView view) {
        view.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, evento -> {
            if (evento.isAltDown() || evento.isMetaDown()) return;
            String tecla;
            if (evento.getCode() == javafx.scene.input.KeyCode.LEFT) tecla = "ArrowLeft";
            else if (evento.getCode() == javafx.scene.input.KeyCode.RIGHT) tecla = "ArrowRight";
            else if (evento.getCode() == javafx.scene.input.KeyCode.UP) tecla = "ArrowUp";
            else if (evento.getCode() == javafx.scene.input.KeyCode.DOWN) tecla = "ArrowDown";
            else if (evento.getCode() == javafx.scene.input.KeyCode.ENTER) tecla = "Enter";
            else return;
            Object formulario = view.getEngine().executeScript(
                    "typeof atajoFormulario === 'function' && atajoFormulario('" + tecla + "'," + evento.isShiftDown() + "," + evento.isControlDown() + ")");
            if (Boolean.TRUE.equals(formulario)) { evento.consume(); return; }
            if (evento.isControlDown() || evento.isShiftDown()) return;
            Object usado = view.getEngine().executeScript(
                    "typeof atajoConsulta === 'function' && atajoConsulta('" + tecla + "')");
            if (Boolean.TRUE.equals(usado)) evento.consume();
        });
    }

    public static void main(String[] args){ launch(args); }
}
