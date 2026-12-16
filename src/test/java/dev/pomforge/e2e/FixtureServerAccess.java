package dev.pomforge.e2e;

/** Public wrapper so tests in other packages can serve the benchmark pages. */
public final class FixtureServerAccess implements AutoCloseable {
    private final FixtureServer server;

    public FixtureServerAccess() throws java.io.IOException {
        server = new FixtureServer();
    }

    public String url(String page) {
        return server.url(page);
    }

    @Override
    public void close() {
        server.close();
    }
}
