/*
 * Файл nfcompat. Обнаружение и запуск `@Mod`-классов чужих модов.
 *
 * Зачем. На NeoForge загрузчик сам находит класс с `@Mod`, вызывает его конструктор
 * (обычно `(IEventBus modBus, ModContainer container)`), и только после этого постит
 * регистрационные события. На Fabric порядок другой: инициализатор AE2 отрабатывает
 * раньше, чем инициализаторы аддонов, поэтому аддон, который регистрируется из своего
 * `onInitialize`, попадает уже после `runRegistrationPhases()` — его `@SubscribeEvent`
 * никто не позовёт, а `Registry.register` упадёт в замороженный реестр.
 *
 * Решение: здесь, в самом начале фаз, находим в classpath классы с `@Mod` и создаём их
 * так же, как NeoForge. Тогда аддон успевает подписаться на `RegisterEvent` и прочие
 * mod-bus события до того, как мы их постим.
 *
 * ВАЖНО: наш шим держит один `NeoForge.EVENT_BUS`, и регистрационные события постятся
 * именно в него, поэтому «mod bus» аддона у нас - тот же объект. Контейнер мода
 * создаётся через `NfCompat.container(id, name, version)`.
 *
 * Отключается флагом `-Dnfcompat.addonDiscovery=false` (по умолчанию включено).
 */
package nfcompat.event;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

import nfcompat.NfCompat;
import nfcompat.scan.ClassFileWalker;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModClassDiscovery {

    public static final String ENABLED_PROPERTY = "nfcompat.addonDiscovery";

    private static final Logger LOG = LoggerFactory.getLogger("nfcompat/mods");

    /** Моды, которые не сканируем: ваниль/лоадер и мы сами. */
    private static final Set<String> SKIP_MODS = Set.of("minecraft", "java", "fabricloader", "ae2");

    private static final String MOD_ANNOTATION = "Lnet/neoforged/fml/common/Mod;";

    private static boolean installed;

    private ModClassDiscovery() {
    }

    /** Найти и создать `@Mod`-классы всех модов. Идемпотентно, вызывается один раз. */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        if (!Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"))) {
            LOG.debug("[nfcompat] обнаружение @Mod отключено (-D{}=false)", ENABLED_PROPERTY);
            return;
        }
        installed = true;

        FabricLoader loader;
        try {
            loader = FabricLoader.getInstance();
        } catch (Throwable t) {
            LOG.debug("[nfcompat] обнаружение @Mod: FabricLoader недоступен ({})", describe(t));
            return;
        }

        // Моды, у которых есть СВОИ Fabric-entrypoints, трогать нельзя: universal-jar
        // (например Controlify) содержит и fabric-, и neoforge-бутстрап, и neoforge-ный
        // помечен @Mod. Создав его на Fabric, мы заставляем мод использовать NeoForge-слой
        // (Controlify так выставлял NeoforgePlatformMainImpl и падал на FMLPaths).
        Set<String> fabricMods = new HashSet<>();
        for (String stage : List.of("main", "client", "server")) {
            try {
                for (var container : loader.getEntrypointContainers(stage, Object.class)) {
                    fabricMods.add(container.getProvider().getMetadata().getId());
                }
            } catch (Throwable ignored) {
                // нет такого stage/сломанный мод - не повод падать
            }
        }

        long start = System.nanoTime();
        List<Found> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (var mod : loader.getAllMods()) {
            var metadata = mod.getMetadata();
            String ownerId = metadata.getId();
            if (SKIP_MODS.contains(ownerId) || fabricMods.contains(ownerId)) {
                continue;
            }
            for (var root : mod.getRootPaths()) {
                try {
                    ClassFileWalker.walk(root, path -> path.endsWith(".class"),
                            data -> scan(data, ownerId, metadata.getName(),
                                    metadata.getVersion().getFriendlyString(), found, seen));
                } catch (Throwable t) {
                    // Сломанный/вложенный jar - не повод падать: остальные моды важнее.
                    LOG.debug("[nfcompat] обнаружение @Mod: корень {} мода {} пропущен: {}",
                            root, ownerId, describe(t));
                }
            }
        }

        Dist dist = FMLEnvironment.dist;
        int started = 0;
        for (Found f : found) {
            if (!f.runsOn(dist)) {
                continue;
            }
            try {
                instantiate(f);
                started++;
            } catch (Throwable t) {
                LOG.warn("[nfcompat] @Mod {} (мод {}) не запустился: {}", f.className, f.modId, describe(t));
            }
        }

        if (!found.isEmpty()) {
            LOG.info("[nfcompat] @Mod-классов найдено: {}, запущено: {} ({} мс)",
                    found.size(), started, (System.nanoTime() - start) / 1_000_000);
        }
    }

    // ------------------------------------------------------------------
    // Сканирование
    // ------------------------------------------------------------------

    /** Найденный `@Mod`-класс и данные из его аннотации. */
    private record Found(String className, String modId, String modName, String modVersion, Dist[] dists) {
        boolean runsOn(Dist current) {
            for (Dist d : dists) {
                if (d == current) {
                    return true;
                }
            }
            return false;
        }
    }

    private static void scan(byte[] data, String ownerId, String ownerName, String ownerVersion,
            List<Found> out, Set<String> seen) {
        var reader = new ClassReader(data);
        var visitor = new ClassVisitor(Opcodes.ASM9) {
            private String className;
            private String modId;
            private Dist[] dists = { Dist.CLIENT, Dist.DEDICATED_SERVER };
            private boolean annotated;

            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                this.className = name.replace('/', '.');
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!MOD_ANNOTATION.equals(descriptor)) {
                    return null;
                }
                annotated = true;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        if ("value".equals(name) && value instanceof String s) {
                            modId = s;
                        }
                    }

                    @Override
                    public AnnotationVisitor visitArray(String name) {
                        if (!"dist".equals(name)) {
                            return null;
                        }
                        var collected = new ArrayList<Dist>();
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitEnum(String n, String desc, String value) {
                                try {
                                    collected.add(Dist.valueOf(value));
                                } catch (IllegalArgumentException ignored) {
                                    // неизвестная сторона - игнорируем
                                }
                            }

                            @Override
                            public void visitEnd() {
                                if (!collected.isEmpty()) {
                                    dists = collected.toArray(new Dist[0]);
                                }
                            }
                        };
                    }
                };
            }

            @Override
            public void visitEnd() {
                if (!annotated || className == null) {
                    return;
                }
                if (!seen.add(className)) {
                    return;
                }
                out.add(new Found(className, modId != null ? modId : ownerId, ownerName, ownerVersion, dists));
            }
        };
        reader.accept(visitor, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    // ------------------------------------------------------------------
    // Запуск
    // ------------------------------------------------------------------

    private static void instantiate(Found f) throws ReflectiveOperationException {
        Class<?> clazz = Class.forName(f.className, true, ModClassDiscovery.class.getClassLoader());
        IEventBus bus = NeoForge.EVENT_BUS;
        ModContainer container = NfCompat.container(f.modId, f.modName, f.modVersion);

        Constructor<?> chosen = null;
        Object[] args = null;
        for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
            Class<?>[] types = ctor.getParameterTypes();
            if (types.length == 2 && IEventBus.class.isAssignableFrom(types[0])
                    && types[1].isAssignableFrom(container.getClass())) {
                chosen = ctor;
                args = new Object[] { bus, container };
                break;
            }
            if (types.length == 1 && IEventBus.class.isAssignableFrom(types[0])) {
                chosen = ctor;
                args = new Object[] { bus };
                break;
            }
            if (types.length == 1 && types[0].isAssignableFrom(container.getClass())) {
                chosen = ctor;
                args = new Object[] { container };
                break;
            }
            if (types.length == 0) {
                chosen = ctor;
                args = new Object[0];
                break;
            }
        }

        if (chosen == null) {
            throw new NoSuchMethodException("нет конструктора (), (IEventBus), (ModContainer) или (IEventBus, ModContainer)");
        }
        chosen.setAccessible(true);
        chosen.newInstance(args);
        LOG.info("[nfcompat] @Mod {} (мод {}) создан", f.modId, f.className);
    }

    private static String describe(Throwable t) {
        var message = t.getMessage();
        return t.getClass().getSimpleName() + (message != null ? ": " + message : "");
    }
}
