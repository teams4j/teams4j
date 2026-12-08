import org.gradle.api.provider.SetProperty

/** Groups a module must not carry in its published runtime graph. */
interface ForbiddenRuntimeDependenciesExtension {
    val groups: SetProperty<String>
}
