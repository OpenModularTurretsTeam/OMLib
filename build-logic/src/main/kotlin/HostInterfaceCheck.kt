import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.net.URLClassLoader

/**
 * Finds interface methods that break in a release jar although every development run works (AbstractMethodError).
 *
 * A mod interface method that has the name and parameters of a method of a Minecraft supertype of an implementing class
 * ({@code interface CamoHost { BlockPos getBlockPos(); }} on a {@code BlockEntity}) is satisfied by the inherited
 * Minecraft method under Mojang names, which a development run uses. A release jar is remapped (intermediary names on
 * Fabric, SRG on Forge), and the remapper renames the Minecraft method but not the interface method, because the
 * interface does not extend the Minecraft class. The class then has no implementation of the interface method.
 * An interface that extends the Minecraft type itself is renamed with it and is fine.
 *
 * Reads the classes of [ownClasses] (the node's compiled source sets) against [classpath] (Mojang names), without
 * running any static initializer. Returns one line per collision, empty if there is none; [skipped] collects the
 * names of classes that could not be loaded (a missing optional dependency), which the check cannot see into.
 *
 * @param modPackage the interfaces to check are the ones in this package prefix (the team's mods share one root)
 */
fun hostInterfaceProblems(ownClasses: List<File>, classpath: List<File>, modPackage: String, skipped: MutableList<String>): List<String> {
    val urls = (ownClasses + classpath).distinct().map { it.toURI().toURL() }.toTypedArray()
    val problems = sortedSetOf<String>()
    URLClassLoader(urls, ClassLoader.getPlatformClassLoader()).use { loader ->
        fun isMinecraft(type: Class<*>) = type.name.startsWith("net.minecraft.")

        /** The class, its superclasses and every interface of them. */
        fun supertypes(type: Class<*>): Set<Class<*>> {
            val all = linkedSetOf<Class<*>>()
            fun add(next: Class<*>?) {
                if (next == null || !all.add(next)) return
                add(next.superclass)
                next.interfaces.forEach { add(it) }
            }
            add(type)
            return all
        }

        fun candidates(type: Class<*>) = type.declaredMethods.filter {
            !Modifier.isStatic(it.modifiers) && !Modifier.isPrivate(it.modifiers) && !it.isSynthetic && !it.isBridge
        }

        fun sameSignature(a: Method, b: Method) = a.name == b.name && a.parameterTypes.contentEquals(b.parameterTypes)

        val names = ownClasses.filter { it.isDirectory }.flatMap { dir ->
            dir.walkTopDown().filter { it.isFile && it.extension == "class" && it.name != "module-info.class" }
                .map { it.relativeTo(dir).invariantSeparatorsPath.removeSuffix(".class").replace('/', '.') }.toList()
        }.distinct()

        for (name in names) {
            try {
                val type = Class.forName(name, false, loader)
                if (type.isInterface) continue
                val supers = supertypes(type)
                val minecraft = supers.filter(::isMinecraft)
                if (minecraft.isEmpty()) continue
                for (host in supers.filter { it.isInterface && it.name.startsWith(modPackage) }) {
                    for (method in candidates(host)) {
                        for (vanilla in minecraft) {
                            if (vanilla.isAssignableFrom(host)) continue
                            if (candidates(vanilla).none { Modifier.isPublic(it.modifiers) || Modifier.isProtected(it.modifiers) }
                                || candidates(vanilla).none { sameSignature(it, method) }) continue
                            problems += "${host.name}.${method.name}(${method.parameterTypes.joinToString { it.simpleName }}) " +
                                "has the name and parameters of ${vanilla.name}.${method.name}, which ${type.name} inherits"
                        }
                    }
                }
            } catch (e: LinkageError) {
                skipped += name
            }
        }
    }
    return problems.toList()
}
