// spark's public API (me.lucko.spark.api: SparkProvider, Spark, statistic.*), compile only. The artifact is
// me.lucko:spark-api:0.1-SNAPSHOT from https://repo.lucko.me/ (documented at spark.lucko.me/docs/Developer-API).
// Checked: the snapshot jar (0.1-20260912.112908-2) exposes the same Spark/StatisticWindow/DoubleAverageInfo
// signatures as the classes inside spark-1.10.124-neoforge.jar that ATM10 8.1 ships. The mod itself (the
// implementation) is NOT a build dependency; the integration is only reached when ModList says spark is loaded.
repositories {
    maven("https://repo.lucko.me/") {
        content { includeGroup("me.lucko") }
    }
}

dependencies {
    "compileOnly"("me.lucko:spark-api:0.1-SNAPSHOT")
}
