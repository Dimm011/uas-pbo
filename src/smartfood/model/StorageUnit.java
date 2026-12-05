package smartfood.model;

import smartfood.exception.InvalidDataException;

/** Unit penyimpanan fisik (chiller, freezer, rak). Suhu aktual dapat berubah (simulasi gangguan). */
public class StorageUnit {
    private final String id;
    private final StorageCondition type;
    private double currentTemperature;

    public StorageUnit(String id, StorageCondition type, double initialTemperature) {
        if (id == null || id.isBlank()) throw new InvalidDataException("ID unit penyimpanan wajib diisi");
        if (type == null) throw new InvalidDataException("Tipe penyimpanan wajib diisi");
        this.id = id;
        this.type = type;
        setCurrentTemperature(initialTemperature);
    }

    public String getId() { return id; }
    public StorageCondition getType() { return type; }
    public double getCurrentTemperature() { return currentTemperature; }

    public void setCurrentTemperature(double temperature) {
        if (temperature < -60 || temperature > 60) {
            throw new InvalidDataException("Suhu di luar rentang sensor (-60..60): " + temperature);
        }
        this.currentTemperature = temperature;
    }

    @Override
    public String toString() {
        return id + " [" + type.getLabel() + ", " + currentTemperature + " C]";
    }
}
