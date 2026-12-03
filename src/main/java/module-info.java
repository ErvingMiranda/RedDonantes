module ni.edu.uam.reddonantes {
    requires javafx.controls;
    requires javafx.fxml;
    requires jakarta.persistence;
    requires org.hibernate.orm.core;
    requires java.sql;
    requires java.net.http;
    requires com.fasterxml.jackson.databind;
    requires net.sf.jasperreports.core;
    requires java.desktop;
    requires org.apache.pdfbox;
    // JasperReports compila las expresiones de los JRXML con javac (com.sun.tools.javac.Main) al primer uso.
    requires jdk.compiler;

    opens ni.edu.uam.reddonantes to javafx.fxml;
    opens ni.edu.uam.reddonantes.controller to javafx.fxml;
    opens ni.edu.uam.reddonantes.model to org.hibernate.orm.core;
    exports ni.edu.uam.reddonantes;
    // JRBeanCollectionDataSource lee las filas de los informes por sus getters públicos.
    exports ni.edu.uam.reddonantes.informes;
}
