module ni.edu.uam.reddonantes {
    requires javafx.controls;
    requires javafx.fxml;
    requires jakarta.persistence;
    requires org.hibernate.orm.core;
    requires java.sql;

    opens ni.edu.uam.reddonantes to javafx.fxml;
    opens ni.edu.uam.reddonantes.controller to javafx.fxml;
    opens ni.edu.uam.reddonantes.model to org.hibernate.orm.core;
    exports ni.edu.uam.reddonantes;
}
