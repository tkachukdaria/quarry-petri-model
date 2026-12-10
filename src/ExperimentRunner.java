import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

public class ExperimentRunner {
    static final double TMOD = 30000, WARMUP = 500;
    static final int RUNS = 100;

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        Files.createDirectories(Path.of("exp"));
        String mode = args.length > 0 ? args[0] : "all";
        if (mode.equals("transient") || mode.equals("all")) { transientPeriod(5, 40000, 50); transientMean(500, 1000, 5); }
        if (mode.equals("runs") || mode.equals("all")) numberOfRuns(20);
        if (mode.equals("estimates") || mode.equals("all")) estimates();
        if (mode.equals("regression") || mode.equals("all")) regression();
        if (mode.equals("anova") || mode.equals("all")) anova();
        if (mode.equals("proposals") || mode.equals("all")) proposals();
    }

    static void transientPeriod(int n, double tmod, double step) throws Exception {
        try (PrintWriter out = new PrintWriter("exp/transient_runs.csv", "UTF-8")) {
            out.println("run;t;exc1;exc2;exc3;crusher;loadExc1;loadExc2;loadExc3;loadCrusher");
            for (int r = 1; r <= n; r++) {
                QuarryResult res = QuarryModel.run(new QuarryParams(), tmod, 0, step);
                for (double[] row : res.series) {
                    StringBuilder sb = new StringBuilder().append(r);
                    for (double v : row) sb.append(';').append(String.format("%.5f", v));
                    out.println(sb);
                }
            }
        }
        System.out.println("transient: exp/transient_runs.csv");
    }

    static void transientMean(int n, double tmod, double step) throws Exception {
        int m = (int) Math.round(tmod / step);
        double[][] sum = new double[m][8];
        for (int r = 0; r < n; r++) {
            QuarryResult res = QuarryModel.run(new QuarryParams(), tmod, 0, step);
            double[] prev = new double[9];
            for (int i = 0; i < m; i++) {
                double[] row = res.series.get(i);
                for (int j = 1; j < 9; j++) sum[i][j - 1] += (row[j] * row[0] - prev[j] * prev[0]) / step / n;
                prev = row;
            }
        }
        try (PrintWriter out = new PrintWriter("exp/transient_mean.csv", "UTF-8")) {
            out.println("t;exc1;exc2;exc3;crusher;loadExc1;loadExc2;loadExc3;loadCrusher");
            for (int i = 0; i < m; i++) {
                StringBuilder sb = new StringBuilder(String.format("%.1f", (i + 1) * step));
                for (double v : sum[i]) sb.append(';').append(String.format("%.5f", v));
                out.println(sb);
            }
        }
        System.out.println("transientMean: exp/transient_mean.csv");
    }

    static void numberOfRuns(int pilot) throws Exception {
        double[][] ms = QuarryModel.replicate(new QuarryParams(), TMOD, WARMUP, pilot);
        String[] names = QuarryResult.names(3);
        System.out.println("runs: змінна;середнє;sigma;eps;p");
        for (int j = 0; j < names.length; j++) {
            double eps = 0.01 * ms[0][j];
            double p = 20 * Math.pow(ms[1][j] / eps, 2);
            System.out.printf("%s;%.4f;%.4f;%.4f;%.1f%n", names[j], ms[0][j], ms[1][j], eps, p);
        }
    }

    static void estimates() throws Exception {
        double[][] v = new double[RUNS][];
        for (int r = 0; r < RUNS; r++) v[r] = QuarryModel.run(new QuarryParams(), TMOD, WARMUP, TMOD).values();
        double[][] ms = QuarryModel.meanAndSd(v);
        String[] names = QuarryResult.names(3);
        double eps = Math.sqrt(20.0 / RUNS);
        System.out.println("estimates: змінна;середнє;sigma;min;max;eps");
        for (int j = 0; j < names.length; j++) {
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (double[] row : v) { mn = Math.min(mn, row[j]); mx = Math.max(mx, row[j]); }
            System.out.printf("%s;%.4f;%.4f;%.4f;%.4f;%.4f%n", names[j], ms[0][j], ms[1][j], mn, mx, eps * ms[1][j]);
        }
    }

    static double[] experiment(Consumer<QuarryParams> change, int runs) throws Exception {
        QuarryParams p = new QuarryParams();
        change.accept(p);
        return QuarryModel.replicate(p, TMOD, WARMUP, runs)[0];
    }

    static void regression() throws Exception {
        double[] x1v = {3, 4.25, 5.5, 6.75, 8}, x2v = {2, 3, 4, 5, 6};
        int n = x1v.length * x2v.length;
        double[][] X = new double[n][];
        double[][] Y = new double[n][];
        int k = 0;
        try (PrintWriter out = new PrintWriter("exp/regression.csv", "UTF-8")) {
            out.println("unload20;unload50;x1;x2;exc;crusher;loadExc;loadCrusher;throughput");
            for (double a : x1v) for (double b : x2v) {
                double[] y = experiment(p -> { p.unloadMean[0] = a; p.unloadMean[1] = b; }, RUNS);
                double x1 = (a - 5.5) / 2.5, x2 = (b - 4) / 2;
                X[k] = new double[]{1, x1, x2, x1 * x2, x1 * x1, x2 * x2};
                Y[k] = new double[]{(y[0] + y[1] + y[2]) / 3, y[3], (y[4] + y[5] + y[6]) / 3, y[7], y[8]};
                out.printf("%.2f;%.2f;%.2f;%.2f;%.4f;%.4f;%.4f;%.4f;%.3f%n", a, b, x1, x2, Y[k][0], Y[k][1], Y[k][2], Y[k][3], Y[k][4]);
                k++;
            }
        }
        String[] resp = {"meanTrucksExc", "meanTrucksCrusher", "loadExc", "loadCrusher", "throughput"};
        System.out.println("regression: відгук;b0;b1;b2;b12;b11;b22;R");
        for (int r = 0; r < resp.length; r++) {
            double[] y = new double[n];
            for (int i = 0; i < n; i++) y[i] = Y[i][r];
            double[] b = leastSquares(X, y);
            double mean = 0, ssRes = 0, ssTot = 0;
            for (double v : y) mean += v / n;
            for (int i = 0; i < n; i++) {
                double f = 0;
                for (int j = 0; j < b.length; j++) f += b[j] * X[i][j];
                ssRes += (y[i] - f) * (y[i] - f);
                ssTot += (y[i] - mean) * (y[i] - mean);
            }
            System.out.printf("%s;%.4f;%.4f;%.4f;%.4f;%.4f;%.4f;%.4f%n", resp[r], b[0], b[1], b[2], b[3], b[4], b[5], Math.sqrt(1 - ssRes / ssTot));
        }
    }

    static double[] leastSquares(double[][] X, double[] y) {
        int m = X[0].length;
        double[][] a = new double[m][m + 1];
        for (int i = 0; i < X.length; i++)
            for (int r = 0; r < m; r++) {
                for (int c = 0; c < m; c++) a[r][c] += X[i][r] * X[i][c];
                a[r][m] += X[i][r] * y[i];
            }
        for (int c = 0; c < m; c++) {
            int piv = c;
            for (int r = c + 1; r < m; r++) if (Math.abs(a[r][c]) > Math.abs(a[piv][c])) piv = r;
            double[] t = a[c]; a[c] = a[piv]; a[piv] = t;
            for (int r = 0; r < m; r++) {
                if (r == c) continue;
                double f = a[r][c] / a[c][c];
                for (int j = c; j <= m; j++) a[r][j] -= f * a[c][j];
            }
        }
        double[] b = new double[m];
        for (int r = 0; r < m; r++) b[r] = a[r][m] / a[r][r];
        return b;
    }

    static void anova() throws Exception {
        String[] levels = {"пріоритет 50 т", "без пріоритету", "пріоритет 20 т"};
        int[][] prio = {{0, 1}, {0, 0}, {1, 0}};
        int q = levels.length, p = RUNS, m = 9;
        double[][][] y = new double[q][p][];
        for (int j = 0; j < q; j++) {
            QuarryParams par = new QuarryParams();
            par.unloadPriority = prio[j].clone();
            for (int s = 0; s < p; s++) y[j][s] = QuarryModel.run(par, TMOD, WARMUP, TMOD).values();
        }
        String[] names = QuarryResult.names(3);
        System.out.println("anova-means: змінна;" + String.join(";", levels));
        for (int v = 0; v < m; v++) {
            StringBuilder sb = new StringBuilder(names[v]);
            for (int j = 0; j < q; j++) { double s = 0; for (int i = 0; i < p; i++) s += y[j][i][v]; sb.append(String.format(";%.4f", s / p)); }
            System.out.println(sb);
        }
        int[] resp = {0, 3, 7, 8};
        System.out.println("anova: змінна;DF;D0;F");
        for (int v : resp) {
            double all = 0;
            double[] mj = new double[q];
            for (int j = 0; j < q; j++) { for (int s = 0; s < p; s++) mj[j] += y[j][s][v] / p; all += mj[j] / q; }
            double sf = 0, s0 = 0;
            for (int j = 0; j < q; j++) {
                sf += p * (mj[j] - all) * (mj[j] - all);
                for (int s = 0; s < p; s++) s0 += (y[j][s][v] - mj[j]) * (y[j][s][v] - mj[j]);
            }
            double df = sf / (q - 1), d0 = s0 / (q * (p - 1));
            System.out.printf("%s;%.6f;%.6f;%.2f%n", names[v], df, d0, df / d0);
        }
    }

    static void proposals() throws Exception {
        String[] names = {"Існуюча система", "Час розвантаження менший на 20 %", "Дві дробівки", "Чотири екскаватори", "Дві дробівки і чотири екскаватори"};
        @SuppressWarnings("unchecked")
        Consumer<QuarryParams>[] changes = new Consumer[]{
            (Consumer<QuarryParams>) p -> { },
            (Consumer<QuarryParams>) p -> { p.unloadMean[0] *= 0.8; p.unloadMean[1] *= 0.8; },
            (Consumer<QuarryParams>) p -> p.crushers = 2,
            (Consumer<QuarryParams>) p -> p.excavators = 4,
            (Consumer<QuarryParams>) p -> { p.crushers = 2; p.excavators = 4; }
        };
        System.out.println("proposals: варіант;meanTrucksExc;meanTrucksCrusher;loadExc;loadCrusher;throughput");
        for (int v = 0; v < names.length; v++) {
            QuarryParams p = new QuarryParams();
            changes[v].accept(p);
            double[][] ms = QuarryModel.replicate(p, TMOD, WARMUP, RUNS);
            int n = p.excavators;
            double exc = 0, load = 0;
            for (int i = 0; i < n; i++) { exc += ms[0][i] / n; load += ms[0][n + 1 + i] / n; }
            System.out.printf("%s;%.4f;%.4f;%.4f;%.4f;%.2f%n", names[v], exc, ms[0][n], load, ms[0][2 * n + 1], ms[0][2 * n + 2]);
        }
    }
}
