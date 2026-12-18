package io.github.dp3510.infra_plane.jcstress;
// java
// mvn
// core
import io.github.dp3510.core.interfaces.logging.LxLogSinkInt;
// sdk
// own

// feat-05: shared no-op log sink for the JCStress suite — same
// convention as core's jcstress/JcstressQuietSink. Every
// ProcessingResult construction emits a log line through
// LogOutputModule's console sink; stress samples construct thousands of
// results per second (expected rejections, eviction warnings), which
// floods the forked JVM stdout, slows the run and once exhausted the
// collector heap. Installing this sink once per fork JVM keeps the
// stress signal (JCStress outcome verdicts) instead of the log noise.
final class JcstressQuietSink implements LxLogSinkInt {

    // VARIABLES
    static final JcstressQuietSink INSTANCE = new JcstressQuietSink();

    // CONSTRUCTORS — private: singleton only
    private JcstressQuietSink(

    ) {
    }

    // LxLogSinkInt
    @Override
    public void print(
        String output,
        boolean errorStream
    ) {
        // intentionally silent — see class comment
    }

}
