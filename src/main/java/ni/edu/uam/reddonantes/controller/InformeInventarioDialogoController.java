package ni.edu.uam.reddonantes.controller;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.stage.Window;
import ni.edu.uam.reddonantes.RedDonantesApplication;
import ni.edu.uam.reddonantes.model.Componente;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.service.InformeService;
import ni.edu.uam.reddonantes.service.InformeService.FiltroInventario;
import ni.edu.uam.reddonantes.service.ValidacionException;
import ni.edu.uam.reddonantes.ui.FormatoFecha;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Parámetros del informe de vencimientos. «Vista previa» solo cierra el diálogo con un rango válido.
public class InformeInventarioDialogoController {

    private static final String TODOS = "Todos";

    @FXML private DialogPane panel;
    @FXML private ButtonType tipoGenerar;
    @FXML private Label lblDesde;
    @FXML private Label lblHasta;
    @FXML private Label lblComponente;
    @FXML private Label lblGrupo;
    @FXML private DatePicker dpDesde;
    @FXML private DatePicker dpHasta;
    @FXML private ComboBox<String> cmbComponente;
    @FXML private ComboBox<String> cmbGrupo;
    @FXML private Label lblErrorRango;

    private final List<GrupoElegible> grupos = new ArrayList<>();
    private FiltroInventario filtro;

    private record GrupoElegible(GrupoAbo abo, FactorRh rh) {
        String texto() {
            return InformeService.textoGrupo(abo, rh);
        }
    }

    static Optional<FiltroInventario> mostrar(Window ventana, FiltroInventario sugerido) {
        FXMLLoader cargador = new FXMLLoader(RedDonantesApplication.class.getResource("informe-inventario-dialogo.fxml"));
        DialogPane panel;
        try {
            panel = cargador.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        InformeInventarioDialogoController controlador = cargador.getController();
        controlador.sugerir(sugerido);
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Informe PDF de Inventario");
        dialogo.setDialogPane(panel);
        if (ventana != null) {
            dialogo.initOwner(ventana);
        }
        return dialogo.showAndWait()
                .filter(tipo -> tipo == controlador.tipoGenerar)
                .map(tipo -> controlador.filtro);
    }

    @FXML
    private void initialize() {
        FormatoFecha.aplicarA(dpDesde);
        FormatoFecha.aplicarA(dpHasta);
        lblDesde.setLabelFor(dpDesde);
        lblHasta.setLabelFor(dpHasta);
        lblComponente.setLabelFor(cmbComponente);
        lblGrupo.setLabelFor(cmbGrupo);

        cmbComponente.getItems().add(TODOS);
        for (Componente componente : Componente.values()) {
            cmbComponente.getItems().add(componente.toString());
        }
        cmbGrupo.getItems().add(TODOS);
        for (GrupoAbo abo : GrupoAbo.values()) {
            for (FactorRh rh : List.of(FactorRh.NEGATIVO, FactorRh.POSITIVO)) {
                GrupoElegible grupo = new GrupoElegible(abo, rh);
                grupos.add(grupo);
                cmbGrupo.getItems().add(grupo.texto());
            }
        }
        cmbComponente.getSelectionModel().selectFirst();
        cmbGrupo.getSelectionModel().selectFirst();

        dpDesde.valueProperty().addListener((propiedad, antes, ahora) -> ocultarError());
        dpHasta.valueProperty().addListener((propiedad, antes, ahora) -> ocultarError());
        // Con un rango inválido el diálogo sigue abierto y explica qué corregir.
        panel.lookupButton(tipoGenerar).addEventFilter(ActionEvent.ACTION, evento -> {
            if (!leer()) {
                evento.consume();
            }
        });
    }

    void sugerir(FiltroInventario sugerido) {
        dpDesde.setValue(sugerido.desde());
        dpHasta.setValue(sugerido.hasta());
        cmbComponente.getSelectionModel().select(sugerido.componente() == null ? 0
                : sugerido.componente().ordinal() + 1);
        cmbGrupo.getSelectionModel().select(sugerido.grupoAbo() == null ? 0
                : grupos.indexOf(new GrupoElegible(sugerido.grupoAbo(), sugerido.factorRh())) + 1);
    }

    private boolean leer() {
        try {
            LocalDate desde = fechaEscrita(dpDesde);
            LocalDate hasta = fechaEscrita(dpHasta);
            InformeService.validarRango(desde, hasta);
            int componente = cmbComponente.getSelectionModel().getSelectedIndex();
            int grupo = cmbGrupo.getSelectionModel().getSelectedIndex();
            GrupoElegible elegido = grupo <= 0 ? null : grupos.get(grupo - 1);
            filtro = new FiltroInventario(desde, hasta, componente <= 0 ? null : Componente.values()[componente - 1],
                    elegido == null ? null : elegido.abo(), elegido == null ? null : elegido.rh());
            return true;
        } catch (ValidacionException e) {
            mostrarError(e.getMessage());
            return false;
        }
    }

    // Lo escrito sin confirmar (sin Enter ni cambio de foco) también cuenta, como en el registro de donaciones.
    private static LocalDate fechaEscrita(DatePicker selector) {
        String texto = selector.getEditor().getText();
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            LocalDate fecha = selector.getConverter().fromString(texto.strip());
            selector.setValue(fecha);
            return fecha;
        } catch (DateTimeParseException e) {
            throw new ValidacionException("Escriba las fechas con el formato dd/mm/aaaa.");
        }
    }

    private void mostrarError(String mensaje) {
        lblErrorRango.setText(mensaje);
        lblErrorRango.setVisible(true);
        lblErrorRango.setManaged(true);
    }

    private void ocultarError() {
        lblErrorRango.setVisible(false);
        lblErrorRango.setManaged(false);
    }
}
