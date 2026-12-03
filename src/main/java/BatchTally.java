import com.duatimber.report.ReportPrinter;
import com.duatimber.tally.ManifestTally;
import com.duatimber.tools.DataGenerator;
import com.duatimber.tools.StressHarness;

// Dua Timber Exporters: daily manifest tally.
// Reads the port's manifest files, one per vessel, totals the weight loaded on each
// vessel, and flags every container over its legal limit before the ship sails.
// Domestic and export consignments have different limits.
// Run "stress" to check the tally stays correct when the workers are busy.
public class BatchTally {

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "generate" -> DataGenerator.generate();
            case "stress" -> StressHarness.run(args.length > 1 ? Integer.parseInt(args[1]) : 200,
                    args.length > 2 ? Integer.parseInt(args[2]) : 16);
            default -> ReportPrinter.print(new ManifestTally().run(8), System.out);
        }
    }
}