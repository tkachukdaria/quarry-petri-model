import java.util.*;

public class EventQuarrySim {
    private record Truck(int exc, int type) { }
    private record Event(double time, long seq, int kind, Truck truck) { }
    private static final int ARRIVE_EXC = 0, LOAD_END = 1, ARRIVE_CR = 2, UNLOAD_END = 3;

    public static QuarryResult run(QuarryParams p, double tmod, double warmup, Random rnd) {
        int n = p.excavators;
        PriorityQueue<Event> events = new PriorityQueue<>(Comparator.comparingDouble(Event::time).thenComparingLong(Event::seq));
        long seq = 0;
        boolean[] excBusy = new boolean[n];
        List<Deque<Truck>> excQueue = new ArrayList<>();
        for (int i = 0; i < n; i++) excQueue.add(new ArrayDeque<>());
        boolean crBusy = false;

        PriorityQueue<double[]> crQueue = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(b[0], a[0]) : Double.compare(a[1], b[1]));
        Map<Long, Truck> waiting = new HashMap<>();
        int[] atExc = new int[n];
        int atCr = 0;
        double[] area = new double[2 * n + 2];
        double tons = 0;
        double tPrev = 0;

        for (int i = 0; i < n; i++)
            for (int t = 0; t < 2; t++)
                for (int c = 0; c < p.trucksPerType[t]; c++)
                    events.add(new Event(0, seq++, ARRIVE_EXC, new Truck(i, t)));

        while (!events.isEmpty()) {
            Event e = events.poll();
            double now = Math.min(e.time(), tmod);
            double from = Math.max(tPrev, warmup);
            if (now > from) {
                for (int i = 0; i < n; i++) {
                    area[i] += atExc[i] * (now - from);
                    area[n + 1 + i] += (excBusy[i] ? 1 : 0) * (now - from);
                }
                area[n] += atCr * (now - from);
                area[2 * n + 1] += (crBusy ? 1 : 0) * (now - from);
            }
            tPrev = now;
            if (e.time() > tmod) break;
            Truck tr = e.truck();
            int i = tr.exc(), t = tr.type();
            switch (e.kind()) {
                case ARRIVE_EXC -> {
                    atExc[i]++;
                    if (!excBusy[i]) {
                        excBusy[i] = true;
                        events.add(new Event(e.time() + exp(rnd, p.loadMean[t]), seq++, LOAD_END, tr));
                    } else excQueue.get(i).addLast(tr);
                }
                case LOAD_END -> {
                    atExc[i]--;
                    excBusy[i] = false;
                    if (!excQueue.get(i).isEmpty()) {
                        Truck next = excQueue.get(i).pollFirst();
                        excBusy[i] = true;
                        events.add(new Event(e.time() + exp(rnd, p.loadMean[next.type()]), seq++, LOAD_END, next));
                    }
                    events.add(new Event(e.time() + p.goTime[t], seq++, ARRIVE_CR, tr));
                }
                case ARRIVE_CR -> {
                    atCr++;
                    if (!crBusy) {
                        crBusy = true;
                        events.add(new Event(e.time() + exp(rnd, p.unloadMean[t]), seq++, UNLOAD_END, tr));
                    } else {
                        long id = seq++;
                        waiting.put(id, tr);
                        crQueue.add(new double[]{p.unloadPriority[t], e.time(), id});
                    }
                }
                case UNLOAD_END -> {
                    atCr--;
                    crBusy = false;
                    if (e.time() >= warmup) tons += p.capacity[t];
                    if (!crQueue.isEmpty()) {
                        Truck next = waiting.remove((long) crQueue.poll()[2]);
                        crBusy = true;
                        events.add(new Event(e.time() + exp(rnd, p.unloadMean[next.type()]), seq++, UNLOAD_END, next));
                    }
                    events.add(new Event(e.time() + p.backTime[t], seq++, ARRIVE_EXC, tr));
                }
            }
        }
        double len = tmod - warmup;
        QuarryResult r = new QuarryResult(n);
        for (int i = 0; i < n; i++) { r.meanTrucksExc[i] = area[i] / len; r.loadExc[i] = area[n + 1 + i] / len; }
        r.meanTrucksCrusher = area[n] / len;
        r.loadCrusher = area[2 * n + 1] / len;
        r.throughput = tons / len * 60;
        return r;
    }

    private static double exp(Random rnd, double mean) {
        return -mean * Math.log(1 - rnd.nextDouble());
    }
}
