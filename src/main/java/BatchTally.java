// Dua Timber Exporters: daily manifest tally.
// This file only starts the program, so that "java BatchTally" keeps working.
// The real work is in the com.duatimber packages: domain, io, tally, report, tools and cli.
public class BatchTally {

    public static void main(String[] args) throws Exception {
        com.duatimber.cli.Cli.main(args);
    }
}