package ni.edu.uam.reddonantes.service;

import ni.edu.uam.reddonantes.model.Donante;

import java.time.LocalDate;

// ultimaDonacion es null si el donante nunca donó.
public record FichaDonante(Donante donante, LocalDate ultimaDonacion, int totalDonaciones, Aptitud aptitud) {
}
