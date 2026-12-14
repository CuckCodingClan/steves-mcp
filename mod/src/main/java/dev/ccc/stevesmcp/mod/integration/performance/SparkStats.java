package dev.ccc.stevesmcp.mod.integration.performance;

import dev.ccc.stevesmcp.core.port.performance.TickReport;
import java.util.ArrayList;
import java.util.List;
import me.lucko.spark.api.Spark;
import me.lucko.spark.api.SparkProvider;
import me.lucko.spark.api.statistic.StatisticWindow;
import me.lucko.spark.api.statistic.misc.DoubleAverageInfo;
import me.lucko.spark.api.statistic.types.DoubleStatistic;
import me.lucko.spark.api.statistic.types.GenericStatistic;

/** The only class that touches the spark API; reached only after {@code ModList.isLoaded("spark")}. */
final class SparkStats {

    private SparkStats() {
    }

    /** Spark statistics, or null when spark is not ready or its API fails. Public spark API only. */
    static TickReport.Spark read() {
        try {
            Spark spark = SparkProvider.get();
            TickReport.Windows tps = null;
            DoubleStatistic<StatisticWindow.TicksPerSecond> t = spark.tps();
            if (t != null) {
                tps = new TickReport.Windows(t.poll(StatisticWindow.TicksPerSecond.SECONDS_10),
                        t.poll(StatisticWindow.TicksPerSecond.MINUTES_1),
                        t.poll(StatisticWindow.TicksPerSecond.MINUTES_5));
            }
            List<TickReport.MsptWindow> mspt = new ArrayList<>();
            GenericStatistic<DoubleAverageInfo, StatisticWindow.MillisPerTick> m = spark.mspt();
            if (m != null) {
                mspt.add(window("10s", m.poll(StatisticWindow.MillisPerTick.SECONDS_10)));
                mspt.add(window("1m", m.poll(StatisticWindow.MillisPerTick.MINUTES_1)));
                mspt.add(window("5m", m.poll(StatisticWindow.MillisPerTick.MINUTES_5)));
            }
            return new TickReport.Spark(tps, mspt, cpu(spark.cpuProcess()), cpu(spark.cpuSystem()));
        } catch (IllegalStateException | LinkageError | RuntimeException e) {
            return null;
        }
    }

    private static TickReport.MsptWindow window(String name, DoubleAverageInfo i) {
        return new TickReport.MsptWindow(name, i.mean(), i.median(), i.percentile95th(), i.percentile(0.99));
    }

    private static TickReport.Windows cpu(DoubleStatistic<StatisticWindow.CpuUsage> s) {
        if (s == null) {
            return null;
        }
        return new TickReport.Windows(s.poll(StatisticWindow.CpuUsage.SECONDS_10),
                s.poll(StatisticWindow.CpuUsage.MINUTES_1), s.poll(StatisticWindow.CpuUsage.MINUTES_15));
    }
}
