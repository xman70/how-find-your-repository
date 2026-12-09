package eyeaccess.buildlogic

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Makes MediaPipe Tasks use its own no-op usage logger (ADR-020).
 *
 * MediaPipe Tasks (tasks-core 1.3.0, and every release back to 0.10.26) creates a usage-statistics
 * logger for each task: `TaskRunner.create` calls `TasksStatsLoggerFactory.create`, which builds a
 * `TasksStatsProtoLogger`. That logger reports session start and end, CPU and GPU input counts,
 * latency, the app's package name and version, and the MediaPipe version to Google through the
 * data-transport library (Clearcut). EyeAccess never sends usage data without consent, and there is
 * no switch to turn this off. MediaPipe ships a no-op logger, `TasksStatsDummyLogger`, with the
 * same `create` signature.
 *
 * This plugin uses the Android Gradle plugin's instrumentation API to replace the body of
 * `TasksStatsLoggerFactory.create(Context, String, String)` with a call to
 * `TasksStatsDummyLogger.create(Context, String, String)` in every variant of the app. The
 * data-transport libraries are then excluded from the build, so no other path can send data.
 * The build fails if the method is not found, so a MediaPipe upgrade cannot silently undo this.
 */
class MediaPipeNoTelemetryPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.plugins.withId("com.android.application") {
            val components = project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
            components.onVariants(components.selector().all()) { variant ->
                variant.instrumentation.transformClassesWith(
                    UseMediaPipeNoOpStatsLogger::class.java,
                    InstrumentationScope.ALL,
                ) {}
            }
        }
    }
}

/** Instruments only MediaPipe's `TasksStatsLoggerFactory`. */
abstract class UseMediaPipeNoOpStatsLogger : AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun isInstrumentable(classData: ClassData): Boolean = classData.className == FACTORY_CLASS

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        StatsLoggerFactoryRewriter(instrumentationContext.apiVersion.get(), nextClassVisitor)

    companion object {
        const val FACTORY_CLASS = "com.google.mediapipe.tasks.core.logging.TasksStatsLoggerFactory"
    }
}

/**
 * Rewrites `create(Context, String, String): TasksStatsLogger` to
 * `return TasksStatsDummyLogger.create(context, taskName, runningMode)`.
 * The new body is straight-line code, so it needs no stack map frames.
 */
internal class StatsLoggerFactoryRewriter(api: Int, next: ClassVisitor) : ClassVisitor(api, next) {
    private var rewritten = false

    override fun visitMethod(
        access: Int,
        name: String,
        descriptor: String,
        signature: String?,
        exceptions: Array<out String>?,
    ): MethodVisitor? {
        val writer = super.visitMethod(access, name, descriptor, signature, exceptions)
        if (name != "create" || descriptor != CREATE_DESCRIPTOR || writer == null) return writer
        writer.visitCode()
        writer.visitVarInsn(Opcodes.ALOAD, 0)
        writer.visitVarInsn(Opcodes.ALOAD, 1)
        writer.visitVarInsn(Opcodes.ALOAD, 2)
        writer.visitMethodInsn(Opcodes.INVOKESTATIC, DUMMY_LOGGER, "create", DUMMY_CREATE_DESCRIPTOR, false)
        writer.visitInsn(Opcodes.ARETURN)
        writer.visitMaxs(3, 3)
        writer.visitEnd()
        rewritten = true
        return null // the original body is dropped
    }

    override fun visitEnd() {
        check(rewritten) {
            "MediaPipe's TasksStatsLoggerFactory has no create(Context, String, String) method any more. " +
                "Review the MediaPipe upgrade before building (ADR-020): its usage logger must stay disabled."
        }
        super.visitEnd()
    }

    private companion object {
        const val CREATE_DESCRIPTOR =
            "(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;)Lcom/google/mediapipe/tasks/core/logging/TasksStatsLogger;"
        const val DUMMY_LOGGER = "com/google/mediapipe/tasks/core/logging/TasksStatsDummyLogger"
        const val DUMMY_CREATE_DESCRIPTOR =
            "(Landroid/content/Context;Ljava/lang/String;Ljava/lang/String;)Lcom/google/mediapipe/tasks/core/logging/TasksStatsDummyLogger;"
    }
}
