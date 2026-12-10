import java.util.List;

public class QuarryResult {
    public final double[] meanTrucksExc;
    public double meanTrucksCrusher;
    public final double[] loadExc;
    public double loadCrusher;
    public double throughput;
    public List<double[]> series;

    public QuarryResult(int excavators) {
        meanTrucksExc = new double[excavators];
        loadExc = new double[excavators];
    }

    public double[] values() {
        int n = meanTrucksExc.length;
        double[] v = new double[2 * n + 3];
        for (int i = 0; i < n; i++) { v[i] = meanTrucksExc[i]; v[n + 1 + i] = loadExc[i]; }
        v[n] = meanTrucksCrusher;
        v[2 * n + 1] = loadCrusher;
        v[2 * n + 2] = throughput;
        return v;
    }

    public static String[] names(int n) {
        String[] s = new String[2 * n + 3];
        for (int i = 0; i < n; i++) { s[i] = "meanTrucksExc" + (i + 1); s[n + 1 + i] = "loadExc" + (i + 1); }
        s[n] = "meanTrucksCrusher";
        s[2 * n + 1] = "loadCrusher";
        s[2 * n + 2] = "throughput";
        return s;
    }
}
