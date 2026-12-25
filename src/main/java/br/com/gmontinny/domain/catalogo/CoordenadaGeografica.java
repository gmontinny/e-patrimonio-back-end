package br.com.gmontinny.domain.catalogo;

public record CoordenadaGeografica(double latitude, double longitude) {

    public CoordenadaGeografica {
        if (latitude < -90.0 || latitude > 90.0)
            throw new IllegalArgumentException("latitude deve estar entre -90 e 90");
        if (longitude < -180.0 || longitude > 180.0)
            throw new IllegalArgumentException("longitude deve estar entre -180 e 180");
    }
}
