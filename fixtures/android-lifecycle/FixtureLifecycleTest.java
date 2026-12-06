final class FixtureLifecycleTest {
    static final class Probe implements FixtureLifecycle.Resource {
        FixtureLifecycle gate;
        boolean fail, active;
        int starts, stops;
        public void start() {
            starts++;
            active = true;
            check(!gate.ready());
            if (fail) throw new IllegalStateException("partial start");
        }
        public void stop() {
            check(!gate.ready());
            stops++;
            active = false;
        }
    }

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    static void rejects(FixtureLifecycle gate, FixtureLifecycle.Build expected,
                        FixtureLifecycle.Build seen) {
        try {
            gate.load(seen);
            throw new AssertionError("accepted mismatched identity");
        } catch (IllegalArgumentException e) {
            check(e.getMessage().contains("expected " + expected));
            check(e.getMessage().contains("seen " + seen));
        }
    }

    public static void main(String[] args) {
        var expected = new FixtureLifecycle.Build(100, args[0]);
        var wrongElf = new FixtureLifecycle.Build(100, args[1]);
        var wrongVersion = new FixtureLifecycle.Build(101, args[0]);
        var p = new Probe();
        var gate = p.gate = new FixtureLifecycle(expected, p);

        rejects(gate, expected, wrongElf);
        rejects(gate, expected, wrongVersion);
        check(p.starts == 0 && p.stops == 0 && !gate.ready());
        gate.load(expected);
        check(gate.ready());
        rejects(gate, expected, wrongElf);
        check(p.starts == 1 && p.stops == 0 && gate.ready());
        gate.teardown();
        gate.teardown();
        gate.teardown();
        check(p.stops == 1 && !gate.ready());

        p.fail = true;
        try {
            gate.load(expected);
            throw new AssertionError("accepted partial start");
        } catch (IllegalStateException e) {
            check(e.getMessage().equals("partial start"));
        }
        check(!gate.ready() && !p.active && p.stops == 2);
        p.fail = false;
        gate.load(expected);
        check(gate.ready());
        gate.teardown();
        check(p.stops == 3 && !gate.ready());
        System.out.println("Passed: ELF mismatch, version mismatch, three teardowns, partial failure, reload");
    }
}
