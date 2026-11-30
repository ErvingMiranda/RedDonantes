package ni.edu.uam.reddonantes.ui;

public enum VarianteEtiqueta {
    OK("etiqueta-ok"),
    AVISO("etiqueta-aviso"),
    ERROR("etiqueta-error"),
    NEUTRA("etiqueta-neutra");

    private final String claseCss;

    VarianteEtiqueta(String claseCss) {
        this.claseCss = claseCss;
    }

    public String getClaseCss() {
        return claseCss;
    }
}
