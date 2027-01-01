import dev.mobilesdklab.feedback.FeedbackInteraction;
import dev.mobilesdklab.feedback.FeedbackResult;
import dev.mobilesdklab.feedback.FeedbackSdk;
import java.nio.file.Path;
import kotlin.Unit;

final class LegacySdkProbe {
    public static void main(String[] args) throws Exception {
        Path expected = Path.of(args[0]).toRealPath();
        for (Class<?> type : new Class<?>[]{FeedbackSdk.class, FeedbackInteraction.class, FeedbackResult.class}) {
            Path actual = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
            if (!expected.equals(actual)) throw new AssertionError("Unexpected SDK source for " + type.getName());
        }

        FeedbackSdk sdk = new FeedbackSdk();
        FeedbackInteraction first = sdk.open(result -> {
            throw new AssertionError("Abandon must not deliver a callback");
        });
        if (first == null || sdk.open(ignored -> Unit.INSTANCE) != null || !sdk.abandon(first)) {
            throw new AssertionError("Legacy open/abandon contract changed");
        }
        FeedbackInteraction second = sdk.open(ignored -> Unit.INSTANCE);
        if (second == null || !sdk.abandon(second)) throw new AssertionError("Slot was not released");
        System.out.println("Precompiled SDK 1.0.0 consumer linked and ran against " + expected.getFileName());
    }
}
