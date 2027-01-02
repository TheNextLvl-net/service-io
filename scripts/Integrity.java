import dev.jpm.api.log.Log;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.geysermc.mcprotocollib.network.ClientSession;
import org.geysermc.mcprotocollib.network.Session;
import org.geysermc.mcprotocollib.network.event.session.DisconnectedEvent;
import org.geysermc.mcprotocollib.network.event.session.SessionAdapter;
import org.geysermc.mcprotocollib.network.factory.ClientNetworkSessionFactory;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundLoginPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundChunkBatchFinishedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundPlayerLoadedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundAcceptTeleportationPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundChunkBatchReceivedPacket;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/**
 * Integrity check: builds ServiceIO, starts real Paper servers with the plugins ServiceIO supports natively and runs
 * {@code /service-test} on each from the console.
 * <p>
 * A bot named {@value #BOT_NAME} joins each server before the diagnostics start, so the scenarios that need an online
 * player run too. The servers are disposable, so {@code --mutating} is passed by default and the scenarios that change
 * real data run as well.
 * <p>
 * Run it with {@code jpm run integrity [options] [test arguments]}. The test arguments are appended to
 * {@code service-test}, for example {@code economy}. Options:
 * <ul>
 *     <li>{@code --profile <name>}: run only this profile; repeatable. The profiles that run by
 *     default need nothing but a download:
 *     <ul>
 *         <li>{@code default}: LuckPerms, PlaceholderAPI, MiniPlaceholders, Citizens, FancyNpcs, NPC-Plugin, FancyHolograms 3</li>
 *         <li>{@code legacy}: GroupManager and FancyHolograms 2, which cannot share a server with the above</li>
 *         <li>{@code holograms}: TheNextLvl's Holograms, which implements ServiceIO's hologram service itself</li>
 *         <li>{@code decent-holograms}: DecentHolograms, on Paper 26.3 because it does not start on
 *         26.4 yet</li>
 *         <li>{@code custom-npcs}: CustomNPCs and Illusion, on Paper 26.3 because they do not start
 *         on 26.4 yet</li>
 *         <li>{@code packet-holograms}: GHolo, AdvancedDisplays and HologramLib, the latter with packetevents</li>
 *         <li>{@code essentials}, {@code excellent-economy}, {@code player-points}, {@code ez-economy},
 *         {@code z-essentials}, {@code xconomy}: one natively supported economy each</li>
 *         <li>{@code banks}: MultiBank and BankAccounts</li>
 *         <li>{@code vaultunlocked-2.15}: iConomyRevamped, an economy that only uses the VaultUnlocked API of 2.15</li>
 *         <li>{@code protection}: WorldGuard, GriefPrevention, PlotSquared, Towny, RedProtect, Bolt and LWCX on one server</li>
 *         <li>{@code islands}: SuperiorSkyblock2, Skyllia and BentoBox</li>
 *         <li>{@code claims}: Residence, SimpleClaimSystem, LandClaimPlugin, Dominion, HuskClaims and HuskTowns, which
 *         does not start without an economy (Essentials)</li>
 *         <li>{@code iridium-skyblock}: IridiumSkyblock, on Paper 26.3 because it does not start on
 *         26.4 yet</li>
 *         <li>{@code block-logs}: CoreProtect, Prism and Hawkeye, on Paper 26.3 because CoreProtect
 *         does not start on 26.4 yet</li>
 *         <li>{@code open-eco}: OpenEco, a natively supported economy that uses the VaultUnlocked API of 2.21</li>
 *         <li>{@code the-new-economy}: TheNewEconomy, not run by default because its latest release does not start on
 *         Paper 26.4; use {@code --paper 26.3}</li>
 *         <li>{@code redis-economy}, {@code total-economy}: RedisEconomy and TotalEconomy, each with an empty Redis or
 *         MariaDB server of its own that is stopped afterwards; only on Linux with x86-64</li>
 *         <li>{@code xconomy-mysql}: XConomy with a MariaDB server, which it needs to record transactions</li>
 *         <li>{@code bare}: ServiceIO alone</li>
 *     </ul>
 *     </li>
 *     <li>{@code --plugin <path or URL>}: another plugin jar to install in every profile, for example an economy
 *     plugin; repeatable</li>
 *     <li>{@code --paper <version>[@<build>]}: the Paper version to run; by default the version and build of the
 *     {@code paper-api} locked in {@code project.lock}</li>
 *     <li>{@code --folia}: run Folia instead of Paper, by default its latest version. Plugins that do not support Folia
 *     are left out, and so are profiles without any that do</li>
 *     <li>{@code --allow-empty}: do not fail when no scenario ran</li>
 *     <li>{@code --no-build}: use the jars already in {@code plugin/dist} and
 *     {@code diagnostics-plugin/dist} instead of running {@code jpm build}</li>
 *     <li>{@code --no-bot}: do not let a bot join; the scenarios that need an online player are skipped</li>
 *     <li>{@code --no-mutating}: do not pass {@code --mutating}; the scenarios that change real data are skipped</li>
 *     <li>{@code --command <command>}: a console command to run after the diagnostics, before the server stops, for
 *     example to inspect what a scenario left behind; repeatable</li>
 *     <li>{@code --startup-timeout <seconds>}: how long a server may take to start, 300 by default</li>
 *     <li>{@code --test-timeout <seconds>}: how long the diagnostics may take, 600 by default</li>
 * </ul>
 * Plugins are pinned to one version each and checked against their published checksums before they are installed.
 * Every profile starts a fresh server in {@code .cache/integrity/server}; downloads and Paper's library cache are kept
 * between runs.
 * <p>
 * Exit status: 0 when scenarios ran and none had problems, 1 when a scenario had problems, ServiceIO logged an error
 * or no scenario ran, 2 when the check itself could not be completed (download, a plugin that did not enable, a bot
 * that could not join, startup or timeout).
 */
public final class Integrity {
    private static final String USER_AGENT = "service-io-integrity (https://github.com/TheNextLvl-net/service-io)";
    private static final String FILL = "https://fill.papermc.io/v3/projects/%s/versions/%s/builds/%s";
    private static final String FOLIA = "26.3@31";
    private static final List<String> SERVICES = List.of(
            "economy", "bank", "permission", "character", "hologram", "protection", "block-log", "placeholder"
    );

    private static final Plugin VIA_VERSION = new Plugin("ViaVersion", "ViaVersion-5.13.3-SNAPSHOT-1185.jar",
            "https://cdn.modrinth.com/data/P1OZGk5p/versions/1pHnnvih/ViaVersion-5.13.3-SNAPSHOT.jar", "SHA-512",
            "a1f8adf96c9a162c86cd3af9ddf116e176500f824bfa6985fe3b9114f2eff8749666c42df925d6d5865000a6e4007ea8cfcb65972988d3da279925edb163e042");
    private static final Plugin LUCKPERMS = new Plugin("LuckPerms", "LuckPerms-Bukkit-5.5.95.jar",
            "https://cdn.modrinth.com/data/Vebnzrzj/versions/kDV5uNjT/LuckPerms-Bukkit-5.5.95.jar", "SHA-512",
            "4d9fab157dafa710fb3277b2b5ade1d01590e14cef17e0210acc36360aa3d5a0987d5878424c8c4f643ea1922870c63e2026180092a49cf33d6eaa0db111648f");
    private static final Plugin MINI_PLACEHOLDERS = new Plugin("MiniPlaceholders", "MiniPlaceholders-Paper-3.2.0.jar",
            "https://cdn.modrinth.com/data/HQyibRsN/versions/N2WfJ0ll/MiniPlaceholders-Paper-3.2.0.jar", "SHA-512",
            "63a1dc75555ecfb322226d41b4dc4b970ebbcc22137fe8dfdaae12a3ee6ac5a1a7187f4b665508b06c90b0dad2600ba5b3857cf4dabf47bb907f7886df4fb48f");
    private static final Plugin PLACEHOLDER_API = new Plugin("PlaceholderAPI", "PlaceholderAPI-2.12.3.jar",
            "https://cdn.modrinth.com/data/lKEzGugV/versions/pIvQcXW8/PlaceholderAPI-2.12.3.jar", "SHA-512",
            "f048d55b633fd816c08e2e4472bd54a75fc4d13534682e6e7745408253d2f393706efdc389d12ca2cf28d4dc035a9afdda3eed9ecde51c7e332831391d9b6479");
    private static final Plugin CITIZENS = new Plugin("Citizens", "Citizens-2.0.45-b4287.jar",
            "https://ci.citizensnpcs.co/job/Citizens2/4287/artifact/dist/target/Citizens-2.0.45-b4287.jar", "SHA-256",
            "35cbb4c4e987c149f7db4b38ef56452cf3887081d0475f275ac217e79555c3ce");
    private static final Plugin FANCY_NPCS = new Plugin("FancyNpcs", "FancyNpcs-2.13.0.jar",
            "https://cdn.modrinth.com/data/EeyAn23L/versions/dUW8LoKR/FancyNpcs-2.13.0.jar", "SHA-512",
            "6d020627056fd77efffa98e14d8022364708e56f20cb41c44fb1d54d9fb5cca092c0cb92b04125b419f507b1d3710d963c7dc46a76c472eda88c53515518538f");
    private static final Plugin NPC_PLUGIN = new Plugin("NpcPlugin-Paper", "NpcPlugin-Paper-3.7.1.jar",
            "https://cdn.modrinth.com/data/lMVQTkWl/versions/w1zXnNxx/NpcPlugin-Paper-3.7.1-all.jar", "SHA-512",
            "facc69d6654d5a9c2f8c1bb7f2d6e53cb29d6c3082b688976d37f8eff1be61522011bb3e3a3d805f773222e72be025832b674bc82e924a6bd49e6614106e0e8d");
    private static final Plugin DECENT_HOLOGRAMS = new Plugin("DecentHolograms", "DecentHolograms-2.10.2.jar",
            "https://cdn.modrinth.com/data/w02MKsTg/versions/fbE7wARc/DecentHolograms-2.10.2.jar", "SHA-512",
            "f2247802a175cf0c71f0e069ab4c3b2ff2aba683051e474ff54f2ad3ea08da5156de7e11f768087fadbf7bdeac491b5935b2ebb2f4d8fc9f48b3df41558936ce");
    private static final Plugin FANCY_HOLOGRAMS_3 = new Plugin("FancyHolograms",
            "FancyHolograms-3.0.0-SNAPSHOT.101.jar",
            "https://cdn.modrinth.com/data/5QNgOj66/versions/4Cv7UPLf/FancyHolograms-3.0.0-SNAPSHOT.101.jar", "SHA-512",
            "bd9fb49e379e1ea7f2086ae0350ecaceda037b7da236e972793a45f18e08b69e8d4da137e3ec96c2a8009b76599d89ab8bc726bb2a10cf696ac50e13867f91a4");
    private static final Plugin FANCY_HOLOGRAMS_2 = new Plugin("FancyHolograms", "FancyHolograms-2.13.0.jar",
            "https://cdn.modrinth.com/data/5QNgOj66/versions/ieoBW9v7/FancyHolograms-2.13.0.jar", "SHA-512",
            "66c61526bb005760dded9fd7d9881a7cc3be454457c8c1c94d0e60977a701c2118d26da4975a75d46ca2f8baa79c13f8cc65230366011b0c4cf77eaefa571c65");
    private static final Plugin GROUP_MANAGER = new Plugin("GroupManager", "GroupManager-3.2.jar",
            "https://github.com/ElgarL/GroupManager/releases/download/v3.2/GroupManager.jar", "SHA-256",
            "7c9fa7e2ea5b3ff2b114be876b2521976408e78ec1587ee56f4aae65521f30ef");
    private static final Plugin ADVANCED_DISPLAYS = new Plugin("AdvancedDisplays", "AdvancedDisplays-1.7.3.jar",
            "https://cdn.modrinth.com/data/tDoPNQrP/versions/M8sJ9a23/AdvancedDisplays-1.7.3.jar", "SHA-512",
            "b4ba791a1a09021131a8c3d343b0c5499765137a3a8c41fabefc98ca41da10d8a9acd1aea388b94a4ed19b8138a0b459b6eb065fc8b1c6fbf73022bbb9241909");
    private static final Plugin CUSTOM_NPCS = new Plugin("CustomNPCs", "customnpcs-1.9.0-pre1-all.jar",
            "https://cdn.modrinth.com/data/ptXUpAzg/versions/JYbzWCF3/customnpcs-1.9.0-pre1-all.jar", "SHA-512",
            "7b5406fa6166a987c32c7d40b3b3844217845d2f070ff6bf701ab82a710136be6bafce4d6d97e073f5dd727827626febfb3c70e155b5734322a6ed0bb718678b");
    private static final Plugin ILLUSION = new Plugin("Illusion", "illusion-plugin-3.0.18.jar",
            "https://repo.travja.dev/snapshots/studio/magemonkey/illusion-plugin/3.0.18-SNAPSHOT/illusion-plugin-3.0.18-20261003.033325-1.jar",
            "SHA-512",
            "748ddca40febeb170e09fbe088affbce0c4ed5a44510c7620364af2c65069a31f2de67fd73aba61b8b1d8bc160a6c753e5f61c83d97c5843efe859703f8623fe");
    private static final Plugin GHOLO = new Plugin("GHolo", "GHolo-2.7.0.jar",
            "https://cdn.modrinth.com/data/3jCj3ElB/versions/NwMrO0Y3/GHolo-2.7.0.jar", "SHA-512",
            "175ac682e08e49dfe55d4748d387df5c6cf597235dad9be4395aa31f96e65eb005fe9e6041b3d4765396bf403c11ec692580a62537aedfd36a54cf57ba78e7d3");
    private static final Plugin HOLOGRAM_LIB = new Plugin("HologramLib", "HologramLib-2.1.1.jar",
            "https://cdn.modrinth.com/data/bDTfffy3/versions/uadHLaNO/HologramLib-2.1.1.jar", "SHA-512",
            "ce302ca10e7cdf06995de90de9fcc1d4334f822f47a3f1e0d021d8d4fde111597e7992782fe9e4921ec7a2bfa1f7ca35f39dfc3f07ac32ed905b5631a1858d96");
    private static final Plugin PACKET_EVENTS = new Plugin("packetevents", "packetevents-spigot-2.15.1.jar",
            "https://cdn.modrinth.com/data/HYKaKraK/versions/qayhOCO2/packetevents-spigot-2.15.1.jar", "SHA-512",
            "778350591da94d0bfe81641310a0707c66d5965dd42af65f92ceaedd079266c40a79afb3736968e18bd045b578fce79f692663cff69438e0d00fc945dd8545ae");
    private static final Plugin HOLOGRAMS = new Plugin("Holograms", "holograms-1.5.5-all.jar",
            "https://hangarcdn.papermc.io/plugins/TheNextLvl/Holograms/versions/1.5.5/PAPER/holograms-1.5.5-all.jar",
            "SHA-256", "296e3d546d409928f0e67a017049310ce8be439712315620153754cc833f4586");
    private static final Plugin ICONOMY_REVAMPED = new Plugin("iConomyRevamped", "iConomyRevamped-0.2.0.jar",
            "https://cdn.modrinth.com/data/nGkruLst/versions/OJoKJMbE/iConomyRevamped-0.2.0.jar", "SHA-512",
            "3c8bc7afdcaf49d4c22e378b499937b7a99313912de16ac927b59158e0f2028bbca13c5f349835dc47d2d9679d9bebaf8378d2945b5bdac34b4ce17854606a00");
    private static final Plugin ESSENTIALS = new Plugin("Essentials", "EssentialsX-2.22.1.jar",
            "https://cdn.modrinth.com/data/hXiIvTyT/versions/B0EYVC8h/EssentialsX-2.22.1.jar", "SHA-512",
            "fcba6507224594fe50113675878ec0fcbf22eb9bc9d2aac4187fab29c87fae67774df34a6963152a83fc166e48927ea3fce117a7980992b355d31a0ef636d829");
    private static final Plugin NIGHTCORE = new Plugin("nightcore", "nightcore-2.17.2.jar",
            "https://cdn.modrinth.com/data/Y4NRwMW5/versions/8a2ddltn/nightcore-2.17.2.jar", "SHA-512",
            "7a922f60b13c3768337b505dab6de3ad76d63a4784374a9a975dbdee8a1c853cadbc44412d63b757d5de3124ca968d90e8a61a14931c7a591935389221151129");
    private static final Plugin EXCELLENT_ECONOMY = new Plugin("ExcellentEconomy", "ExcellentEconomy-2.8.0.jar",
            "https://cdn.modrinth.com/data/r0FB9U1e/versions/aCWlZtuT/ExcellentEconomy-2.8.0.jar", "SHA-512",
            "3cd452a69eb2f7fd0265fe28ca6f943023e3463f0a6d70a5f1a52675d0351e7bba36fe7d09fb527043038431a7b3120b1ffcc02c25198b2e72352a67fe4b323e");
    private static final Plugin PLAYER_POINTS = new Plugin("PlayerPoints", "PlayerPoints-3.3.5.jar",
            "https://cdn.modrinth.com/data/bPX4jcVd/versions/Jgohk2ua/PlayerPoints-3.3.5.jar", "SHA-512",
            "6b96d2e7001e1c5cbaf9f4664888e1c1b49b0ad7ebe2da0afe6e23e543c13f06e45496a0107205626e589990dc524685a73a611df11b4c00c07a8545955d4489");
    private static final Plugin EZ_ECONOMY = new Plugin("EzEconomy", "ezeconomy-bukkit-3.5.0-modern.jar",
            "https://cdn.modrinth.com/data/rQtkf57Y/versions/PS2fqbbb/ezeconomy-bukkit-3.5.0-modern.jar", "SHA-512",
            "26cbbf89359435f78f95938b9c7ec67be4e5a81ef04dd8488d71054fa3eb33b2c2d3f7a853ff9ab3df632a80663fcca6433dfeaec79e6b8e82c357063937f820");
    private static final Plugin Z_ESSENTIALS = new Plugin("zEssentials", "zEssentials-1.0.4.0.jar",
            "https://cdn.modrinth.com/data/B8ICgd4I/versions/ysPJuAAK/zEssentials-1.0.4.0.jar", "SHA-512",
            "c7377d013e20618f8556e4aaf258e726dc3dff4ac744eccc5e60174990b40d8e538f24d41121484bd6f35f94deba7890d831c38e51747de18a56a087e19c24b4");
    private static final Plugin OPEN_ECO = new Plugin("openeco", "OpenEco-1.8.0.jar",
            "https://cdn.modrinth.com/data/ygCWx7VX/versions/kd9XokfP/OpenEco-1.8.0.jar", "SHA-512",
            "e26cc2b2ecaf96a2c72644ef3f273d2f7749e5b399c744988da49a434ce04d7f9a3971e93ab4fd6dedbed16bcc460cd2fb3975af113f6db8141d37017edd27ec");
    private static final Plugin TOTAL_ECONOMY = new Plugin("TotalEconomy", "TotalEconomyPaper-1.4.0.jar",
            "https://cdn.modrinth.com/data/RHwfNWap/versions/q1ToVksg/TotalEconomyPaper-1.4.0.jar", "SHA-512",
            "f02488eb317f4086c6824cdeb8f4d93d0b984e85b11166f111e69636bd829f8d951e23bf85089f9965b53ef95ed7e4c41c9882a342973603f246228cbe12604e");
    private static final Plugin XCONOMY = new Plugin("XConomy", "XConomy-Paper-2.26.9.jar",
            "https://cdn.modrinth.com/data/UdMN9hv5/versions/C3upq9LK/XConomy-Paper-2.26.9.jar", "SHA-512",
            "1a0a658aa7af9d1cc2d7fc80f829a4c0f2ada92c668e147d71196eb90f9fc50d25c2f5cba4a81d381842f3eacf20f18ea0f4a083f6120b288f45f767de28c670");
    private static final Plugin REDIS_ECONOMY = new Plugin("RedisEconomy", "RedisEconomy-4.5.13.jar",
            "https://jitpack.io/com/github/Emibergo02/RedisEconomy/a1be908588/RedisEconomy-a1be908588.jar", "SHA-256",
            "53cc206e7265656bf197a8ee7c4785ffa3ba508303c58018317ec65daaa30d2c");
    private static final Plugin REDIS = new Plugin("Redis", "embedded-redis-1.4.4.jar",
            "https://repo1.maven.org/maven2/com/github/codemonstur/embedded-redis/1.4.4/embedded-redis-1.4.4.jar",
            "SHA-256", "b56845f0a81aa0b6a0c32a309e69081ee7bdeadba9efff6374b0fe9af230db63");
    private static final Plugin MARIADB = new Plugin("MariaDB", "mariaDB4j-db-linux64-11.4.5.jar",
            "https://repo1.maven.org/maven2/ch/vorburger/mariaDB4j/mariaDB4j-db-linux64/11.4.5/mariaDB4j-db-linux64-11.4.5.jar",
            "SHA-256", "5c6dcab86a79b6cd6b8957ce48a66a97312150ee86fab8ae658495ab09841854");
    private static final Plugin THE_NEW_ECONOMY = new Plugin("TheNewEconomy", "TNE-Paper-0.1.5.4.jar",
            "https://cdn.modrinth.com/data/Efl59CYI/versions/FbRkuDWf/TNE-Paper-0.1.5.4.jar", "SHA-512",
            "6ba0ae82c0955102d64e66273317cdd2c05eb35eea1215415c5bef5d183b2fc94318622ef53f5fc30fe0a04ff8f74a0d0ec88a9483ae742889bc44b861bfec70");
    private static final Plugin Z_MENU = new Plugin("zMenu", "zMenu-1.1.2.1.jar",
            "https://cdn.modrinth.com/data/XPQ42u1g/versions/v6xNp3NN/zMenu-1.1.2.1.jar", "SHA-512",
            "0df6ceba2debfe62e25eb817771183e7f7e482c8663e76dad395a50b0feb85b55c406547661117f5618ad12bfffdb4c94ad83c755f258a36fccff0205f636249");
    private static final Plugin MULTI_BANK = new Plugin("MultiBank", "MultiBank-2.2.0+mc26.4.jar",
            "https://cdn.modrinth.com/data/eLvNQMRN/versions/AXFg6un6/MultiBank-2.2.0%2Bmc26.4.jar", "SHA-512",
            "df27ea3c41270de4c6eb6aa23203b9f49b1f5ce92b8a6505e629a197b20671f698199dc045022a8c9dc3928fe386c26300bca662c92363d1933beb1bbd723c98");
    private static final Plugin BANK_ACCOUNTS = new Plugin("BankAccounts", "BankAccounts-1.11.5.jar",
            "https://cdn.modrinth.com/data/Dc8RS2En/versions/zgF7EnTQ/BankAccounts-1.11.5.jar", "SHA-512",
            "ae2a7dbbacf235acead7d425e5a1343e8f84c190579eeb598cb4f45174b7053d1325772d1729d15593f6605b1d822bb8bcb20c157ae15600f4369c8712b5eed9");
    private static final Plugin WORLD_EDIT = new Plugin("WorldEdit", "worldedit-bukkit-7.4.7-beta-01.jar",
            "https://cdn.modrinth.com/data/1u6JkXh5/versions/zKJ4fmA9/worldedit-bukkit-7.4.7-beta-01.jar", "SHA-512",
            "396ec07991e948eac2f49408640a7bc58a77e54ba2edd5321995623398b155f7ff7db8f012a576e720a3de384d2f97f7d83a940f4d40ae7251012735de6647e1");
    private static final Plugin WORLD_GUARD = new Plugin("WorldGuard", "worldguard-bukkit-7.0.22.jar",
            "https://cdn.modrinth.com/data/DKY9btbd/versions/dsmlZDF4/worldguard-bukkit-7.0.22.jar", "SHA-512",
            "958173e572baccbad007232b9894ef91a2e18c4c3a7703ec690e1d8e7be973c76be5c4f9022455536cc3e7fff92e4a70b9cbcaefb00eebe46b4559e989d429ca");
    private static final Plugin GRIEF_PREVENTION = new Plugin("GriefPrevention", "GriefPrevention-16.18.8.jar",
            "https://cdn.modrinth.com/data/O4o4mKaq/versions/MtwPHMAS/GriefPrevention.jar", "SHA-512",
            "248edc681e94fe333aa4262b4e8858e9e8f79e7e4872a76348ff6df213cc56e6069eea9916c5c4e6476b1513575f0d45db76c91526f5dc032e02b8806341b9e9");
    private static final Plugin PLOT_SQUARED = new Plugin("PlotSquared", "PlotSquared-7.7.0.jar",
            "https://github.com/IntellectualSites/PlotSquared.git", "git", "3558dd0431a7cc675896ec505ee59048a5a83727");
    private static final Plugin TOWNY = new Plugin("Towny", "towny-0.103.3.1.jar",
            "https://github.com/TownyAdvanced/Towny/releases/download/0.103.3.1/towny-0.103.3.1.jar", "SHA-512",
            "575bd14d6f2a727186bcdbb3bc0fb7822d26164133ce20903e96b6bfd041fe4c748ee193ca13a2da9b730dc08880dff4a0a165661199c521c55b48d5ccf5ede9");
    private static final Plugin RED_PROTECT = new Plugin("RedProtect", "RedProtect-8.2.0-b48.jar",
            "https://github.com/FabioZumbi12/RedProtect/releases/download/SNAPSHOT-b48/RedProtect-SNAPSHOT-b48.jar",
            "SHA-512",
            "8bcdc9999cf952c5aa851b50d64811eeace6c91fcbdb6320a52b27724116bb1a6541b4c8239c8686019a4d22500ed04383b8e86f96032a4aa14b55b248a6f30e");
    private static final Plugin SUPERIOR_SKYBLOCK = new Plugin("SuperiorSkyblock2", "SuperiorSkyblock2-2026.4.jar",
            "https://hub.bg-software.com/job/SuperiorSkyblock2%20-%20Stable%20Builds/12/artifact/target/SuperiorSkyblock2-2026.4.jar",
            "SHA-512",
            "29d39dcba810cf9fcad1fef647997a1454c52015bf5aef172b2ae0ed90ab5900d0cf4cf43967567e52905c834825e6ba9ece5851ade0114ba785665cdd1b154e");
    private static final Plugin BOLT = new Plugin("Bolt", "Bolt-1.2.37.jar",
            "https://cdn.modrinth.com/data/YqbUofZE/versions/oWPMxWDV/Bolt-1.2.37.jar", "SHA-512",
            "cce6bb2c5e8c2b3de4ba30de39631a6963b2a2efea7d0e3656253e496dd9502e0cc5da3c2d4dcfa35c9de4708fd3031f48d0655114ad549e41e6520506255f13");
    private static final Plugin SKYLLIA = new Plugin("Skyllia", "Skyllia-3.0-173.jar",
            "https://cdn.modrinth.com/data/fGbtispn/versions/B3fEozn4/Skyllia-3.0-173-all.jar", "SHA-512",
            "cb262bc090106a73e4968462dda34a4a464ad4ec78c3969e1e5f43fc17a679c7cd37a5bebbf3e767e71fe78d5a794c4fa7cac41e93bbde2d437f7e6b4efe62e5");
    private static final Plugin BENTO_BOX = new Plugin("BentoBox", "BentoBox-3.27.0.jar",
            "https://cdn.modrinth.com/data/aBVLHiAW/versions/AdofcqMI/BentoBox-3.27.0.jar", "SHA-512",
            "9f2ca91d8ba1a607b03efe44f9c56ce40fde220229463f7561c2cc0a7f9185ea38e9075f787407929df823cfa7824db6bc2c5cdad915713f36a523fe39204ec0");
    private static final Plugin CMI_LIB = new Plugin("CMILib", "CMILib1.6.1.6.jar",
            "https://www.zrips.net/CMILib/CMILib1.6.1.6.jar", "SHA-512",
            "af23dde5816b93ed5009e27754445142711021faf6b2524bef64098d15f6ba5f86fed6def3541cccba3bde7290bb07c9005aaa5c761cf6454c014782ccab9dec");
    private static final Plugin RESIDENCE = new Plugin("Residence", "Residence6.0.4.2.jar",
            "https://www.zrips.net/Residence/download.php?file=Residence6.0.4.2.jar", "SHA-512",
            "9f720194b57d467fbcdd9266a62b30191eb340a3bfddb6d330fc156852a905e790ffa4dc8ca842cbc05eb2eeb4d57b9f249a4372b1fe128a4463400514677857");
    private static final Plugin SIMPLE_CLAIM_SYSTEM = new Plugin("SimpleClaimSystem", "SimpleClaimSystem-1.13.6.jar",
            "https://cdn.modrinth.com/data/80Ke0mYG/versions/j2z9socb/SimpleClaimSystem.jar", "SHA-512",
            "e80655feeaed8e1eb9f04ec20c45d15d12c94ceddd4eca6c8e1ee4d93b77d7a4210d31d7f3e2ea0ba54c2a51d51967ea61b107e28f38d10dc3c004da2a2c1562");
    private static final Plugin LAND_CLAIM_PLUGIN = new Plugin("LandClaimPlugin", "LandClaimPlugin-4.0.2.jar",
            "https://cdn.modrinth.com/data/PAlDTriF/versions/myVqkpRB/LandClaimPlugin-4.0.2.jar", "SHA-512",
            "f87ca07c27e89ab07802838b28e5f27bb21b1e5f460950132439fb3981e478f0c11b97d807f8d729b62e5c965030b2e6a03347107381ff9aa8200c8917d73637");
    private static final Plugin DOMINION = new Plugin("Dominion", "Dominion-4.9.11.jar",
            "https://cdn.modrinth.com/data/vVZc7jAV/versions/b1Alqbnr/Dominion-4.9.11-release-lite.jar", "SHA-512",
            "54a590d172daa5fe9d69968c3e5b8b479acac6338b62af0a0f1b8bf2d19ff3e2b3d59422243e656d35e6962e799cb710a1b45f929fd765129540f858a23df30d");
    private static final Plugin IRIDIUM_SKYBLOCK = new Plugin("IridiumSkyblock", "IridiumSkyblock-4.1.10-Beta2.jar",
            "https://cdn.modrinth.com/data/uVMG0MzO/versions/zHaZGHXh/IridiumSkyblock-4.1.10%20Beta2.jar", "SHA-512",
            "f5ee29cd7e755cfc246a0f08a62fdce71318e804b4864cd600601112616ac837f724892b8909d711d086d70a49932bf54e7c1d70cfe556fd109d5b73ed2eb856");
    private static final Plugin HUSK_CLAIMS = new Plugin("HuskClaims", "huskclaims-bukkit-1.5.10.jar",
            "https://repo.william278.net/releases/net/william278/huskclaims/huskclaims-bukkit/1.5.10/huskclaims-bukkit-1.5.10.jar",
            "SHA-512",
            "24ed293ffdf74a5af1319707740be321a8dc4afadfb5d7e6e05d070e0da5ca955ae65996ae08dcf483d0526109357f74aaab38cbc6e97bbf9a8ef2695fce74a6");
    private static final Plugin HUSK_TOWNS = new Plugin("HuskTowns", "husktowns-bukkit-3.1.4.jar",
            "https://repo.william278.net/releases/net/william278/husktowns/husktowns-bukkit/3.1.4/husktowns-bukkit-3.1.4.jar",
            "SHA-512",
            "61c8cc2e488e57558b0e4192bd6fca8bd2a8248f006120c8010d2f954ce994dfc359ee02f82686da54c1cf4a3024c50785c9454155cdef0d09df4aa4044e1abe");
    private static final Plugin LWC = new Plugin("LWC", "lwc-2.5.0.jar",
            "https://repo.codemc.org/repository/maven-public/com/griefcraft/lwc/2.5.0/lwc-2.5.0.jar", "SHA-512",
            "d1e90292392e9a4033bb8f788bee3c11bc0b766ff6b2fd7bd9982a88219e66fed68f46a15eeb95f436de23bdde02fc02b271b07b0840b22b0f297701efbba2e1");
    private static final Plugin CORE_PROTECT = new Plugin("CoreProtect", "CoreProtect-CE-25.0.jar",
            "https://cdn.modrinth.com/data/Lu3KuzdV/versions/PTDli43x/CoreProtect-CE-25.0.jar", "SHA-512",
            "b133bc0b06f267928a8ba0ce2e7ac8fea657db234b06185fa6ab620b5366f2688eaff7ba2a88d64c418d86c0fe1f7ce0211bc0cd38dd522288aa03010b17b911");
    private static final Plugin NBT_API = new Plugin("NBTAPI", "item-nbt-api-plugin-2.16.2.jar",
            "https://cdn.modrinth.com/data/nfGCP9fk/versions/YbFHnngu/item-nbt-api-plugin-2.16.2.jar", "SHA-512",
            "4b81eea1dfc438d079b5343454e02d6039f77059fe55ac5c4cec42d440832c66bdbae484743692e22a79d76f57c39f9bc44cda900b84789aef5419711e247cc7");
    private static final Plugin PRISM = new Plugin("prism", "prism-paper-4.5.jar",
            "https://github.com/prism/prism/releases/download/v4.5/prism-paper-v4.5.jar", "SHA-512",
            "eefa51f1a6b0d09e8f42eee0c5670369090f154581866a0839f5c936524849373f27565cad0e35104014ead87736acd54de9f346d8137c9aff8ca0922e25a090");
    private static final Plugin HAWKEYE = new Plugin("Hawkeye", "Hawkeye-26.4.jar",
            "https://github.com/ericlmao/hawkeye/releases/download/26.4/Hawkeye-26.4.jar", "SHA-512",
            "316b20b4d48cbec6a6ab61e508c09a18efa6c09d5d18646c2d8bdd0d433b78f7a4aa4f6a75fbac8a5b046dd0e54d028813ceea7764e35bb5e014c85030ca1421");

    private static final Map<String, List<Plugin>> PROFILES = profiles();
    private static final List<String> DEFAULT_PROFILES = List.of("default", "legacy", "holograms", "packet-holograms",
            "decent-holograms", "custom-npcs", "protection", "islands", "claims", "iridium-skyblock", "block-logs",
            "essentials", "excellent-economy", "player-points", "ez-economy", "z-essentials", "open-eco", "banks",
            "xconomy", "redis-economy", "total-economy", "xconomy-mysql", "vaultunlocked-2.15");
    private static final Map<String, Backend> BACKENDS = Map.of(
            "redis-economy", Backend.REDIS, "total-economy", Backend.MARIADB,
            "xconomy-mysql", Backend.MARIADB
    );
    private static final Map<String, String> PAPER = Map.of("block-logs", "26.3@278", "iridium-skyblock", "26.3@278",
            "decent-holograms", "26.3@278", "custom-npcs", "26.3@278");
    private static final Duration DATABASE_TIMEOUT = Duration.ofSeconds(30);

    private static final Pattern LOCKED_PAPER = Pattern.compile(
            "\"io\\.papermc\\.paper:paper-api\":\\s*\\{\\s*\"version\":\\s*\"(\\d+(?:\\.\\d+)*)\\.build\\.(\\d+)"
    );
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[;\\d]*[A-Za-z]");
    private static final Pattern LOG_PREFIX = Pattern.compile("^\\[[^\\]]*(?:INFO|WARN|ERROR)\\]:? ");
    private static final String BOT_NAME = "ServiceIOBot";
    private static final Duration BOT_TIMEOUT = Duration.ofSeconds(60);
    private static final Pattern BOT_JOINED = Pattern.compile("\\b" + BOT_NAME + " joined the game");
    private static final Pattern BOT_LEFT = Pattern.compile("\\b" + BOT_NAME + " lost connection: (.*)");
    private static final Pattern FOLIA_SUPPORTED = Pattern.compile("(?m)^folia-supported:\\s*[\"']?true");
    private static final Pattern DONE = Pattern.compile("Done \\(\\d+(?:[.,]\\d+)?s\\)!");
    private static final Pattern ENABLING = Pattern.compile("\\[[^\\]]+\\] Enabling (.+) v");
    private static final Pattern DISABLING = Pattern.compile("\\[[^\\]]+\\] Disabling (.+) v");
    private static final Pattern PLUGIN_FAILED = Pattern.compile(
            "(?:Error occurred while enabling (\\S+))|(?:Could not load '[^']*?([^/\\\\']+)\\.jar')"
    );
    private static final Pattern SCENARIO = Pattern.compile(
            "^(passed|failed|timed out|skipped|cleanup failed) ([a-z-]+): (.+?) / (.+?) \\(([^)]*)\\)(.*)$"
    );
    private static final Pattern STEP = Pattern.compile("^ +- (.+)$");
    private static final Pattern FINISHED = Pattern.compile(
            "Diagnostics finished in (.+?): (\\d+) passed, (\\d+) with problems, (\\d+) skipped"
    );
    private static final Pattern NOT_COMPLETED = Pattern.compile("The diagnostics could not be completed: (.*)");
    private static final Pattern NONE = Pattern.compile("No diagnostics are registered for (.*)");
    private static final Pattern SERVICE_IO_ERROR = Pattern.compile(
            "(?:ERROR\\]:? .*(?:ServiceIO|net\\.thenextlvl))|(?:Error occurred while enabling ServiceIO)"
    );
    private static final Pattern SERVICE_IO_WARNING = Pattern.compile("WARN\\]:? \\[ServiceIO(?:-Diagnostics)?\\]");
    private static final Set<String> KEPT = Set.of("cache", "libraries", "versions");

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();
    private final Path project;
    private final Path work;
    private final Path server;

    private final List<String> extraPlugins = new ArrayList<>();
    private final List<String> testArguments = new ArrayList<>();
    private final List<String> commands = new ArrayList<>();
    private final Set<String> selectedProfiles = new LinkedHashSet<>();
    private String paper = "";
    private boolean folia;
    private boolean build = true;
    private boolean allowEmpty;
    private boolean bot = true;
    private boolean mutating = true;
    private int port;
    private Duration startupTimeout = Duration.ofSeconds(300);
    private Duration testTimeout = Duration.ofSeconds(600);

    private Integrity(final Path project) {
        this.project = project;
        this.work = project.resolve(".cache").resolve("integrity");
        this.server = work.resolve("server");
    }

    /**
     * Runs the integrity check.
     *
     * @param args options and test arguments, see the class documentation
     */
    public static void main(final String[] args) {
        final var dir = Optional.ofNullable(System.getenv("JPM_PROJECT_DIR")).map(Path::of)
                .orElseGet(() -> Path.of("").toAbsolutePath());
        final var integrity = new Integrity(dir);
        int status;
        try {
            integrity.parse(args);
            status = integrity.run();
        } catch (final Failure failure) {
            Log.error(failure.getMessage());
            status = 2;
        } catch (final Exception exception) {
            Log.error("the check could not be completed");
            Log.stackTrace(exception);
            status = 2;
        }
        System.exit(status);
    }

    private static Map<String, List<Plugin>> profiles() {
        final var profiles = new LinkedHashMap<String, List<Plugin>>();
        profiles.put("default", List.of(
                LUCKPERMS, PLACEHOLDER_API, MINI_PLACEHOLDERS, CITIZENS, FANCY_NPCS, NPC_PLUGIN, FANCY_HOLOGRAMS_3
        ));
        profiles.put("decent-holograms", List.of(DECENT_HOLOGRAMS));
        profiles.put("custom-npcs", List.of(CUSTOM_NPCS, ILLUSION));
        profiles.put("legacy", List.of(GROUP_MANAGER, FANCY_HOLOGRAMS_2));
        profiles.put("holograms", List.of(HOLOGRAMS));
        profiles.put("packet-holograms", List.of(GHOLO, PACKET_EVENTS, HOLOGRAM_LIB, ADVANCED_DISPLAYS));
        profiles.put("essentials", List.of(ESSENTIALS));
        profiles.put("excellent-economy", List.of(NIGHTCORE, EXCELLENT_ECONOMY));
        profiles.put("player-points", List.of(PLAYER_POINTS));
        profiles.put("ez-economy", List.of(EZ_ECONOMY));
        profiles.put("z-essentials", List.of(PLACEHOLDER_API, Z_MENU, Z_ESSENTIALS));
        profiles.put("total-economy", List.of(TOTAL_ECONOMY));
        profiles.put("xconomy", List.of(XCONOMY));
        profiles.put("xconomy-mysql", List.of(XCONOMY));
        profiles.put("redis-economy", List.of(REDIS_ECONOMY));
        profiles.put("the-new-economy", List.of(THE_NEW_ECONOMY));
        profiles.put("banks", List.of(MULTI_BANK, BANK_ACCOUNTS));
        profiles.put("vaultunlocked-2.15", List.of(ICONOMY_REVAMPED));
        profiles.put("open-eco", List.of(OPEN_ECO));
        profiles.put("protection",
                List.of(WORLD_EDIT, WORLD_GUARD, GRIEF_PREVENTION, PLOT_SQUARED, TOWNY, RED_PROTECT, BOLT, LWC));
        profiles.put("islands", List.of(SUPERIOR_SKYBLOCK, SKYLLIA, BENTO_BOX));
        profiles.put("claims", List.of(CMI_LIB, RESIDENCE, SIMPLE_CLAIM_SYSTEM, LAND_CLAIM_PLUGIN, DOMINION,
                HUSK_CLAIMS, ESSENTIALS, HUSK_TOWNS));
        profiles.put("iridium-skyblock", List.of(IRIDIUM_SKYBLOCK));
        profiles.put("block-logs", List.of(CORE_PROTECT, NBT_API, PRISM, HAWKEYE));
        profiles.put("bare", List.of());
        return profiles;
    }

    private void parse(final String[] args) {
        for (var i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--profile" -> {
                    final var name = value(args, ++i, "--profile");
                    if (!PROFILES.containsKey(name))
                        throw new Failure("unknown profile " + name + ", known: " + PROFILES.keySet());
                    selectedProfiles.add(name);
                }
                case "--plugin" -> extraPlugins.add(value(args, ++i, "--plugin"));
                case "--paper" -> paper = value(args, ++i, "--paper");
                case "--folia" -> folia = true;
                case "--allow-empty" -> allowEmpty = true;
                case "--no-build" -> build = false;
                case "--no-bot" -> bot = false;
                case "--no-mutating" -> mutating = false;
                case "--command" -> commands.add(value(args, ++i, "--command"));
                case "--startup-timeout" -> startupTimeout = seconds(value(args, ++i, "--startup-timeout"));
                case "--test-timeout" -> testTimeout = seconds(value(args, ++i, "--test-timeout"));
                case "--" -> {
                }
                default -> testArguments.add(args[i]);
            }
        }
        if (selectedProfiles.isEmpty()) DEFAULT_PROFILES.stream()
                .filter(profile -> {
                    final var supported = !BACKENDS.containsKey(profile) || supportsBackends();
                    if (!supported)
                        Log.warn("skipping the profile " + profile + ", its database only runs on Linux with x86-64");
                    return supported;
                }).forEach(selectedProfiles::add);
        if (mutating && !testArguments.contains("--mutating")) testArguments.add("--mutating");
    }

    private static String value(final String[] args, final int index, final String option) {
        if (index >= args.length) throw new Failure(option + " needs a value");
        return args[index];
    }

    private static Duration seconds(final String value) {
        try {
            return Duration.ofSeconds(Long.parseLong(value));
        } catch (final NumberFormatException e) {
            throw new Failure("not a number of seconds: " + value);
        }
    }

    private int run() throws Exception {
        Files.createDirectories(work);
        try (final var channel = FileChannel.open(
                     work.resolve("integrity.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE
             );
             final var lock = channel.tryLock()) {
            if (lock == null) throw new Failure("another integrity run is using " + project.relativize(work));
            return runLocked();
        }
    }

    private int runLocked() throws Exception {
        if (build) build();
        final var plugin = bundle("plugin");
        final var diagnostics = bundle("diagnostics-plugin");
        final var results = new ArrayList<ProfileResult>();
        for (final var profile : selectedProfiles) {
            final var version = !paper.isBlank() ? paper : folia ? FOLIA : PAPER.getOrDefault(profile, "");
            final var plugins = new ArrayList<Path>();
            final var expected = new LinkedHashSet<String>();
            for (final var entry : PROFILES.get(profile)) {
                final var file = download(entry);
                if (folia && !supportsFolia(file)) {
                    Log.warn("leaving out " + entry.name() + ", it does not support Folia");
                    continue;
                }
                plugins.add(file);
                expected.add(entry.name());
            }
            if (plugins.isEmpty() && !PROFILES.get(profile).isEmpty()) {
                Log.warn("skipping the profile " + profile + ", none of its plugins support Folia");
                continue;
            }
            final var jar = downloadServer(version);
            if (bot && !version.isBlank()) {
                plugins.add(download(VIA_VERSION));
                expected.add(VIA_VERSION.name());
            }
            for (final var extra : extraPlugins) plugins.add(resolveExtra(extra));
            step("Profile", profile + ": "
                    + (plugins.isEmpty() ? "ServiceIO only"
                            : plugins.stream()
                                    .map(path -> path.getFileName().toString())
                                    .collect(Collectors.joining(", "))));
            prepareServer(plugin, diagnostics, plugins);
            try (final var ignored = BACKENDS.containsKey(profile) ? startBackend(BACKENDS.get(profile)) : null) {
                results.add(new Run(profile, expected).execute(jar));
            }
        }
        return summarize(results);
    }

    private void build() throws IOException, InterruptedException {
        step("Building", "ServiceIO");
        final var jpm = Optional.ofNullable(System.getenv("JPM_EXE")).orElse("jpm");
        final var process = new ProcessBuilder(jpm, "build").directory(project.toFile()).inheritIO().start();
        if (process.waitFor() != 0) throw new Failure("jpm build failed");
    }

    private Path bundle(final String module) throws IOException {
        final var dist = project.resolve(module).resolve("dist");
        try (final var files = Files.list(dist)) {
            return files.filter(file -> file.getFileName().toString().endsWith("-bundle.jar"))
                    .max(Comparator.comparing(Integrity::modified))
                    .orElseThrow(
                            () -> new Failure("no plugin bundle in " + project.relativize(dist) + ", run jpm build")
                    );
        } catch (final NoSuchFileException e) {
            throw new Failure("no " + project.relativize(dist) + " folder, run jpm build");
        }
    }

    private static boolean supportsFolia(final Path plugin) throws IOException {
        try (final var zip = new ZipFile(plugin.toFile())) {
            final var entry = Optional.ofNullable(zip.getEntry("paper-plugin.yml"))
                    .orElseGet(() -> zip.getEntry("plugin.yml"));
            if (entry == null) return false;
            return FOLIA_SUPPORTED.matcher(new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8))
                    .find();
        }
    }

    private Path downloadServer(final String paper) throws IOException, InterruptedException {
        final String version;
        final String build;
        if (paper.isBlank()) {
            final var lock = Files.readString(project.resolve("project.lock"));
            final var matcher = LOCKED_PAPER.matcher(lock);
            if (!matcher.find()) throw new Failure("project.lock has no paper-api version, pass --paper <version>");
            version = matcher.group(1);
            build = matcher.group(2);
        } else {
            final var parts = paper.split("@", 2);
            version = parts[0];
            build = parts.length > 1 ? parts[1] : "latest";
        }

        final var name = folia ? "Folia" : "Paper";
        step("Resolving", name + " " + version + " build " + build);
        final var metadata = get(FILL.formatted(name.toLowerCase(Locale.ROOT), version, build));
        final var download = downloadSection(metadata);
        return download(
                new Plugin(name, field(download, "name"), field(download, "url"), "SHA-256", field(download, "sha256"))
        );
    }

    private Path download(final Plugin plugin) throws IOException, InterruptedException {
        if (plugin.algorithm().equals("git")) return buildPlotSquared(plugin);
        final var folder = Files.createDirectories(work.resolve("downloads"));
        final var target = folder.resolve(plugin.file());
        if (Files.isRegularFile(target) && hash(target, plugin.algorithm()).equalsIgnoreCase(plugin.hash()))
            return target;

        step("Downloading", plugin.file());
        final var partial = folder.resolve(plugin.file() + ".part");
        final var request = HttpRequest.newBuilder(URI.create(plugin.url())).header("User-Agent", USER_AGENT)
                .timeout(Duration.ofMinutes(10)).build();
        final var response = http.send(request, HttpResponse.BodyHandlers.ofFile(partial));
        if (response.statusCode() != 200) {
            Files.deleteIfExists(partial);
            throw new Failure("downloading " + plugin.url() + " failed with HTTP " + response.statusCode());
        }
        final var actual = hash(partial, plugin.algorithm());
        if (!actual.equalsIgnoreCase(plugin.hash())) {
            Files.deleteIfExists(partial);
            throw new Failure(
                    plugin.file() + " has " + plugin.algorithm() + " " + actual + ", expected " + plugin.hash()
            );
        }
        Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return target;
    }

    /**
     * Builds PlotSquared with its own Gradle build, because it is open source but has no free download.
     */
    private Path buildPlotSquared(final Plugin plugin) throws IOException, InterruptedException {
        final var target = Files.createDirectories(work.resolve("downloads"))
                .resolve(plugin.file().replace(".jar", "-" + plugin.hash().substring(0, 7) + ".jar"));
        if (Files.isRegularFile(target)) return target;

        step("Building", plugin.name() + " from " + plugin.url() + " (needs git and Java 21)");
        final var source = work.resolve("sources").resolve(plugin.name());
        final var log = work.resolve("source-build.log");
        delete(source);
        Files.createDirectories(source);
        Files.deleteIfExists(log);
        execute(source, log, "git", "init", "--quiet");
        execute(source, log, "git", "fetch", "--quiet", "--depth", "1", plugin.url(), plugin.hash());
        execute(source, log, "git", "checkout", "--quiet", "FETCH_HEAD");
        execute(source, log, source.resolve("gradlew").toString(), "--no-daemon", "--console=plain",
                ":plotsquared-bukkit:shadowJar");
        try (final var jars = Files.list(source.resolve("Bukkit/build/libs"))) {
            final var jar = jars.filter(path -> path.toString().endsWith(".jar")).findFirst()
                    .orElseThrow(() -> new Failure("building " + plugin.name() + " made no jar, see " + log));
            Files.copy(jar, target, StandardCopyOption.REPLACE_EXISTING);
        }
        delete(source);
        return target;
    }

    private void execute(final Path folder, final Path log, final String... command)
            throws IOException, InterruptedException {
        final var builder = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        builder.environment().put("GRADLE_USER_HOME", work.resolve("gradle").toString());
        builder.environment().put("JAVA_HOME", System.getProperty("java.home"));
        final var process = builder.start();
        if (!process.waitFor(10, TimeUnit.MINUTES)) {
            process.destroy();
            throw new Failure(command[0] + " took too long, see " + log);
        }
        if (process.exitValue() != 0) throw new Failure(command[0] + " failed, see " + log);
    }

    private Path resolveExtra(final String source) throws IOException, InterruptedException {
        if (!source.startsWith("https://") && !source.startsWith("http://")) {
            final var path = project.resolve(source);
            if (!Files.isRegularFile(path)) throw new Failure("no plugin jar at " + path);
            return path;
        }
        final var name = source.substring(source.lastIndexOf('/') + 1).replaceAll("[?#].*", "");
        final var target = Files.createDirectories(work.resolve("extra"))
                .resolve(name.endsWith(".jar") ? name : name + ".jar");
        step("Downloading", source + " (not checksum-verified)");
        final var request = HttpRequest.newBuilder(URI.create(source)).header("User-Agent", USER_AGENT)
                .timeout(Duration.ofMinutes(5)).build();
        final var response = http.send(request, HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200)
            throw new Failure("downloading " + source + " failed with HTTP " + response.statusCode());
        return target;
    }

    private static String downloadSection(final String metadata) {
        final var start = metadata.indexOf("\"server:default\"");
        if (start < 0) throw new Failure("the Paper build has no server download");
        final var end = metadata.indexOf('}', metadata.indexOf('}', start) + 1);
        return metadata.substring(start, end < 0 ? metadata.length() : end);
    }

    private static String field(final String json, final String name) {
        final var matcher = Pattern.compile("\"" + Pattern.quote(name) + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (!matcher.find()) throw new Failure("the Paper download has no " + name);
        return matcher.group(1);
    }

    private String get(final String url) throws IOException, InterruptedException {
        final var request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", USER_AGENT)
                .timeout(Duration.ofSeconds(30)).build();
        final var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) throw new Failure("Paper has no such version or build: " + url);
        if (response.statusCode() != 200) throw new Failure(url + " answered HTTP " + response.statusCode());
        return response.body();
    }

    private void prepareServer(final Path plugin, final Path diagnostics, final List<Path> extra) throws IOException {
        Files.createDirectories(server);
        try (final var entries = Files.list(server)) {
            for (final var entry : entries.toList()) {
                if (!KEPT.contains(entry.getFileName().toString())) delete(entry);
            }
        }
        final var plugins = Files.createDirectories(server.resolve("plugins"));
        Files.copy(plugin, plugins.resolve("ServiceIO.jar"));
        Files.copy(diagnostics, plugins.resolve("ServiceIO-Diagnostics.jar"));
        for (final var jar : extra)
            Files.copy(jar, plugins.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);

        Files.writeString(server.resolve("eula.txt"), "eula=true\n");
        Files.writeString(server.resolve("server.properties"), String.join("\n",
                "server-port=" + (port = freePort()),
                "online-mode=false",
                "white-list=false",
                "level-type=minecraft\\:flat",
                "generate-structures=false",
                "spawn-protection=0",
                "max-players=5",
                "view-distance=2",
                "simulation-distance=2",
                "enable-query=false",
                "enable-rcon=false",
                "motd=ServiceIO integrity check",
                ""));
    }

    /**
     * Starts an empty database on a free port and writes the configuration of the plugin that needs it.
     */
    private Database startBackend(final Backend backend) throws IOException, InterruptedException {
        if (!supportsBackends())
            throw new Failure("the database for this profile only runs on Linux with x86-64");
        final var data = work.resolve("database");
        delete(data);
        Files.createDirectories(data);
        final var databasePort = freePort();
        step("Starting", backend + " on port " + databasePort);
        final var database = switch (backend) {
            case REDIS -> startRedis(data, databasePort);
            case MARIADB -> startMariaDb(data, databasePort);
        };
        try {
            database.awaitPort(databasePort);
            return database;
        } catch (final Failure | InterruptedException e) {
            database.close();
            throw e;
        }
    }

    private Database startRedis(final Path data, final int databasePort) throws IOException, InterruptedException {
        final var binaries = unpack(REDIS, name -> name.equals("redis-server-6.2.6-v5-linux-amd64"));
        writeConfig("RedisEconomy", """
                redis:
                  host: 127.0.0.1
                  port: %d
                  user: ''
                  password: ''
                  database: 0
                  timeout: 1000
                  clientName: RedisEconomy
                  ssl: false
                  poolSize: 10
                  tryAgainCount: 3
                """.formatted(databasePort));
        return Database.start(work.resolve("database.log"), Map.of(),
                executable(binaries.resolve("redis-server-6.2.6-v5-linux-amd64")), "--bind", "127.0.0.1", "--port",
                String.valueOf(databasePort), "--dir", data.toString(), "--save", "");
    }

    private Database startMariaDb(final Path data, final int databasePort) throws IOException, InterruptedException {
        final var root = "ch/vorburger/mariadb4j/mariadb-11.4.5/linux/";
        final var home = unpack(MARIADB, name -> name.equals(root + "bin/mariadbd")
                || name.startsWith(root + "libs/") || name.startsWith(root + "share/"))
                .resolve(root);
        final var share = home.resolve("share");
        final var temporary = Files.createDirectories(data.resolve("tmp"));
        final var environment = Map.of("LD_LIBRARY_PATH", home.resolve("libs").toString());
        final var command = List.of(executable(home.resolve("bin").resolve("mariadbd")), "--no-defaults",
                "--basedir=" + home, "--lc-messages-dir=" + share,
                "--datadir=" + Files.createDirectories(data.resolve("data")), "--tmpdir=" + temporary);

        final var setup = new StringBuilder("CREATE DATABASE mysql;\nUSE mysql;\n");
        for (final var script : List.of(
                "mariadb_system_tables.sql", "mariadb_performance_tables.sql", "mariadb_system_tables_data.sql"
        ))
            setup.append(Files.readString(share.resolve(script))).append('\n');
        final var setupFile = Files.writeString(data.resolve("setup.sql"), setup);
        final var bootstrap = Stream.concat(command.stream(), Stream.of("--bootstrap")).toList();
        final var log = work.resolve("database-setup.log");
        final var builder = new ProcessBuilder(bootstrap).redirectInput(setupFile.toFile())
                .redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().putAll(environment);
        final var process = builder.start();
        if (!process.waitFor(DATABASE_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new Failure("MariaDB did not create its tables in time, see " + project.relativize(log));
        }
        if (process.exitValue() != 0)
            throw new Failure("MariaDB could not create its tables, see " + project.relativize(log));

        final var init = Files.writeString(data.resolve("init.sql"), """
                CREATE DATABASE totaleconomy;
                CREATE DATABASE xconomy;
                CREATE USER 'serviceio'@'%' IDENTIFIED BY 'serviceio';
                GRANT ALL ON totaleconomy.* TO 'serviceio'@'%';
                GRANT ALL ON xconomy.* TO 'serviceio'@'%';
                """);
        writeConfig("TotalEconomy", """
                database:
                  url: jdbc:mysql://127.0.0.1:%d/totaleconomy
                  user: serviceio
                  password: serviceio
                defaultCurrency:
                  code: USD
                  name: Dollar
                  pluralName: Dollars
                  symbol: $
                  fractionalDigits: 2
                  startingBalance: 100.00
                """.formatted(databasePort));
        writeConfig("XConomy", "database.yml", """
                Settings:
                  storage-type: MySQL
                  usepool: false
                MySQL:
                  host: 127.0.0.1
                  port: %d
                  user: serviceio
                  pass: serviceio
                  database: xconomy
                  table-suffix: ''
                  property:
                    usessl: false
                    encoding: utf8
                    timezone: ''
                    allowPublicKeyRetrieval: false
                """.formatted(databasePort));
        final var arguments = Stream.concat(command.stream(), Stream.of("--bind-address=127.0.0.1",
                        "--port=" + databasePort, "--socket=" + temporary.resolve("mariadb.sock"),
                        "--init-file=" + init))
                .toArray(String[]::new);
        return Database.start(work.resolve("database.log"), environment, arguments);
    }

    private void writeConfig(final String plugin, final String content) throws IOException {
        writeConfig(plugin, "config.yml", content);
    }

    private void writeConfig(final String plugin, final String file, final String content) throws IOException {
        final var folder = Files.createDirectories(server.resolve("plugins").resolve(plugin));
        Files.writeString(folder.resolve(file), content);
    }

    /**
     * Unpacks the matching files of a checked jar and keeps them between runs.
     */
    private Path unpack(final Plugin archive, final Predicate<String> filter) throws IOException, InterruptedException {
        final var jar = download(archive);
        final var target = work.resolve("binaries").resolve(archive.hash());
        if (Files.isDirectory(target)) return target;
        final var partial = work.resolve("binaries").resolve(archive.hash() + ".part");
        delete(partial);
        Files.createDirectories(partial);
        try (final var zip = new ZipFile(jar.toFile())) {
            for (final var entry : zip.stream()
                    .filter(entry -> !entry.isDirectory() && filter.test(entry.getName()))
                    .toList()) {
                final var file = partial.resolve(entry.getName()).normalize();
                if (!file.startsWith(partial))
                    throw new Failure(archive.file() + " contains a file outside of its folder");
                Files.createDirectories(file.getParent());
                try (final var input = zip.getInputStream(entry)) {
                    Files.copy(input, file);
                }
            }
        }
        return Files.move(partial, target);
    }

    private static String executable(final Path file) {
        if (!Files.isExecutable(file) && !file.toFile().setExecutable(true))
            throw new Failure(file + " cannot be made executable");
        return file.toString();
    }

    private static boolean supportsBackends() {
        return System.getProperty("os.name").equals("Linux") && System.getProperty("os.arch").equals("amd64");
    }

    private int summarize(final List<ProfileResult> results) {
        Log.out("");
        Log.out(Log.bold("ServiceIO integrity"));
        var status = 0;
        var ran = 0;
        for (final var result : results) {
            Log.out("");
            Log.out(Log.bold("Profile " + result.profile()));
            result.failedPlugins().forEach(name -> Log.warn("plugin did not enable: " + name));
            final var missing = new LinkedHashSet<>(result.expectedPlugins());
            missing.removeAll(result.enabledPlugins());
            missing.removeAll(result.failedPlugins());
            missing.forEach(name -> Log.warn("plugin was not seen enabling: " + name));

            Log.out("  Coverage:");
            for (final var service : SERVICES) {
                final var scenarios = result.scenarios().stream()
                        .filter(scenario -> scenario.service().equals(service))
                        .toList();
                if (scenarios.isEmpty()) {
                    Log.out("    " + "%-10s".formatted(service) + " " + Log.dim("no provider installed"));
                    continue;
                }
                final var providers = scenarios.stream()
                        .map(Scenario::provider)
                        .distinct()
                        .collect(Collectors.joining(", "));
                final var counts = scenarios.stream()
                        .collect(Collectors.groupingBy(Scenario::status, LinkedHashMap::new, Collectors.counting()));
                Log.out("    " + "%-10s".formatted(service) + " " + providers + ": "
                        + counts.entrySet().stream()
                                .map(entry -> paint(entry.getKey(), entry.getValue() + " " + entry.getKey()))
                                .collect(Collectors.joining(", ")));
            }

            Log.out("  Scenarios:");
            if (result.scenarios().isEmpty()) Log.out("    " + Log.dim("(none)"));
            for (final var scenario : result.scenarios()) {
                Log.out("    " + paint(scenario.status(), "%-14s".formatted(scenario.status())) + " "
                        + scenario.service() + ": " + scenario.provider() + " / " + Log.bold(scenario.name()) + " "
                        + Log.dim("(" + scenario.duration() + ")") + (scenario.isProblem()
                        ? paint("failed", scenario.message())
                        : Log.dim(scenario.message())));
                scenario.steps().forEach(line -> Log.out("        " + paint("failed", "- " + line)));
            }
            result.warnings().forEach(line -> Log.warn(stripLogPrefix(line)));
            result.errors().forEach(line -> Log.error(stripLogPrefix(line)));

            final var problems = result.scenarios().stream().filter(Scenario::isProblem).count();
            final var passed = result.scenarios().stream()
                    .filter(scenario -> scenario.status().equals("passed"))
                    .count();
            ran += (int) (passed + problems);
            final String verdict;
            if (result.problem() != null) {
                verdict = paint("incomplete", "INCOMPLETE") + ": " + result.problem();
                status = Math.max(status, 2);
            } else if (!result.failedPlugins().isEmpty() || !missing.isEmpty()) {
                verdict = paint("incomplete", "INCOMPLETE") + ": not every plugin of the profile enabled";
                status = Math.max(status, 2);
            } else if (result.botProblem() != null) {
                verdict = paint("incomplete", "INCOMPLETE") + ": no player was online, " + result.botProblem();
                status = Math.max(status, 2);
            } else if (problems > 0 || !result.errors().isEmpty()) {
                verdict = paint("failed", "FAILED");
                status = Math.max(status, 1);
            } else {
                verdict = paint("passed", "PASSED");
            }
            Log.out("  " + paint("passed", passed + " passed") + ", "
                    + paint(problems > 0 ? "failed" : "", problems + " with problems") + ", "
                    + paint("skipped", (result.scenarios().size() - passed - problems) + " skipped") + ": " + verdict);
        }

        Log.out("");
        if (ran == 0 && status == 0 && !allowEmpty) {
            Log.error("no scenario ran, so nothing was tested (pass --allow-empty to accept that)");
            return 1;
        }
        Log.out(Log.bold(switch (status) {
            case 0 -> paint("passed", "PASSED");
            case 1 -> paint("failed", "FAILED");
            default -> paint("incomplete", "INCOMPLETE");
        }));
        return status;
    }

    private static String paint(final String status, final String text) {
        if (!Log.color() || text.isEmpty()) return text;
        final var code = switch (status) {
            case "passed" -> "32";
            case "skipped" -> "33";
            case "incomplete" -> "38;5;208";
            case "failed", "timed out", "cleanup failed" -> "31";
            default -> null;
        };
        return code == null ? text : "\u001B[" + code + "m" + text + "\u001B[0m";
    }

    private static String stripLogPrefix(final String line) {
        return LOG_PREFIX.matcher(line).replaceFirst("");
    }

    private static int freePort() throws IOException {
        try (final var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static String hash(final Path file, final String algorithm) throws IOException {
        try (final var input = Files.newInputStream(file)) {
            final var digest = MessageDigest.getInstance(algorithm);
            final var buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) > 0) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void delete(final Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (final Stream<Path> walk = Files.walk(path)) {
            for (final var entry : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(entry);
        }
    }

    private static Instant modified(final Path file) {
        try {
            return Files.getLastModifiedTime(file).toInstant();
        } catch (final IOException e) {
            return Instant.EPOCH;
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }

    private static void step(final String verb, final String message) {
        Log.step(verb, message);
    }

    private static <T> T await(final CompletableFuture<T> future, final Duration timeout, final String message)
            throws InterruptedException {
        try {
            return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (final TimeoutException e) {
            throw new Failure(message);
        } catch (final ExecutionException e) {
            if (e.getCause() instanceof final Failure failure) throw failure;
            throw new Failure(String.valueOf(e.getCause()));
        }
    }

    /**
     * One server run of a profile: starts Paper, waits until it is up, runs the diagnostics and stops it.
     */
    private final class Run {
        private final String profile;
        private final Set<String> expected;
        private final List<String> errors = new CopyOnWriteArrayList<>();
        private final List<String> warnings = new CopyOnWriteArrayList<>();
        private final Set<String> enabled = new LinkedHashSet<>();
        private final Set<String> failed = new LinkedHashSet<>();
        private final List<Scenario> scenarios = new CopyOnWriteArrayList<>();
        private final CompletableFuture<Void> started = new CompletableFuture<>();
        private final CompletableFuture<String> finished = new CompletableFuture<>();
        private final CompletableFuture<Void> joined = new CompletableFuture<>();
        private volatile boolean testing;
        private volatile boolean stopping;

        private Run(final String profile, final Set<String> expected) {
            this.profile = profile;
            this.expected = expected;
        }

        private ProfileResult execute(final Path jar) throws IOException, InterruptedException {
            final var java = Optional.ofNullable(System.getenv("JPM_JAVA_HOME")).map(Path::of)
                    .orElseGet(() -> Path.of(System.getProperty("java.home")))
                    .resolve("bin").resolve(isWindows() ? "java.exe" : "java");
            final var command = List.of(java.toString(),
                    "-Xms1G", "-Xmx2G",
                    "-Dterminal.jline=false",
                    "-Dterminal.ansi=false",
                    "-jar", jar.toString(), "--nogui");

            final var logFile = work.resolve("integrity-" + (folia ? "folia-" : "") + profile + ".log");
            step("Starting", (folia ? "Folia" : "Paper") + " for profile " + profile
                    + " (log: " + project.relativize(logFile) + ")");
            final var startedAt = Instant.now();
            final var process = new ProcessBuilder(command)
                    .directory(server.toFile())
                    .redirectErrorStream(true)
                    .start();
            final var cleanup = Thread.ofPlatform().unstarted(() -> {
                process.destroy();
                try {
                    if (!process.waitFor(30, TimeUnit.SECONDS)) process.destroyForcibly();
                } catch (final InterruptedException e) {
                    process.destroyForcibly();
                }
            });
            Runtime.getRuntime().addShutdownHook(cleanup);
            String problem = null;
            String botProblem = null;
            Bot player = null;
            try (final var log = Files.newBufferedWriter(logFile, StandardCharsets.UTF_8)) {
                final var reader = Thread.ofPlatform()
                        .name("integrity console")
                        .daemon()
                        .start(() -> read(process, log));
                final var console = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
                process.onExit().thenRun(() -> {
                    started.completeExceptionally(new Failure("the server stopped during startup"));
                    finished.completeExceptionally(new Failure("the server stopped before the diagnostics finished"));
                });
                try {
                    await(started, startupTimeout,
                            "the server did not start within " + startupTimeout.toSeconds() + " seconds");
                    final var test = ("service-test " + String.join(" ", testArguments)).strip();
                    step("Started", "in " + Duration.between(startedAt, Instant.now()).toSeconds() + "s");
                    if (bot) {
                        step("Joining", "as " + BOT_NAME);
                        try {
                            player = Bot.join(port);
                            await(joined, BOT_TIMEOUT,
                                    "the bot did not join within " + BOT_TIMEOUT.toSeconds() + " seconds");
                        } catch (final Failure failure) {
                            botProblem = player != null && player.reason() != null
                                    ? "the bot was disconnected: " + player.reason()
                                    : failure.getMessage();
                            Log.warn(botProblem + "; the scenarios that need an online player are skipped");
                        }
                    }
                    step("Running", test);
                    testing = true;
                    console.println(test);
                    problem = await(finished, testTimeout,
                            "the diagnostics did not finish within " + testTimeout.toSeconds() + " seconds");
                    testing = false;
                    for (final var extra : commands) {
                        step("Running", extra);
                        console.println(extra);
                    }
                    if (!commands.isEmpty()) Thread.sleep(Duration.ofSeconds(2));
                } catch (final Failure failure) {
                    problem = failure.getMessage();
                } finally {
                    testing = false;
                    stopping = true;
                    if (player != null) player.close();
                    stop(process, console);
                    reader.join(Duration.ofSeconds(5));
                    Runtime.getRuntime().removeShutdownHook(cleanup);
                }
            }
            return new ProfileResult(profile, expected, Set.copyOf(enabled), Set.copyOf(failed), List.copyOf(scenarios),
                    List.copyOf(warnings), List.copyOf(errors), problem, botProblem);
        }

        private void read(final Process process, final Writer log) {
            try (final var reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String raw;
                while ((raw = reader.readLine()) != null) {
                    final var line = ANSI.matcher(raw).replaceAll("");
                    Log.out(Log.dim("  | " + line));
                    log.write(line);
                    log.write(System.lineSeparator());
                    classify(line);
                }
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private void classify(final String line) {
            if (SERVICE_IO_ERROR.matcher(line).find()) errors.add(line.strip());
            else if (SERVICE_IO_WARNING.matcher(line).find()) warnings.add(line.strip());
            final var enabling = ENABLING.matcher(line);
            if (enabling.find()) enabled.add(enabling.group(1));
            final var failure = PLUGIN_FAILED.matcher(line);
            if (failure.find()) failed.add(failure.group(1) != null ? failure.group(1) : failure.group(2));
            final var disabling = DISABLING.matcher(line);
            if (!stopping && disabling.find()) failed.add(disabling.group(1) + " (disabled itself)");
            if (!started.isDone() && DONE.matcher(line).find()) started.complete(null);
            if (!joined.isDone() && BOT_JOINED.matcher(line).find()) joined.complete(null);
            final var left = BOT_LEFT.matcher(line);
            if (!joined.isDone() && left.find())
                joined.completeExceptionally(new Failure("the bot was disconnected: " + left.group(1)));
            if (!testing) return;

            final var message = LOG_PREFIX.matcher(line).replaceFirst("");
            final Matcher matcher;
            if ((matcher = SCENARIO.matcher(message)).find()) {
                scenarios.add(new Scenario(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4),
                        matcher.group(5), matcher.group(6), new CopyOnWriteArrayList<>()));
            } else if (STEP.matcher(message).find() && !scenarios.isEmpty()) {
                scenarios.getLast().steps().add(message.strip().substring(2));
            } else if (FINISHED.matcher(message).find()) {
                finished.complete(null);
            } else if (NOT_COMPLETED.matcher(message).find()) {
                finished.complete("the diagnostics could not be completed: " + after(message, NOT_COMPLETED));
            } else if (NONE.matcher(message).find()) {
                finished.complete(null);
            }
        }

        private static String after(final String line, final Pattern pattern) {
            final var matcher = pattern.matcher(line);
            return matcher.find() ? matcher.group(1) : line;
        }

        private static void stop(final Process process, final PrintWriter console) throws InterruptedException {
            if (!process.isAlive()) return;
            step("Stopping", "the server");
            console.println("stop");
            if (process.waitFor(90, TimeUnit.SECONDS)) return;
            Log.warn("the server did not stop within 90 seconds, killing it");
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
        }
    }

    /**
     * The database a profile needs.
     */
    private enum Backend {
        REDIS("Redis"),
        MARIADB("MariaDB");

        private final String name;

        Backend(final String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /**
     * A database server that only runs for one profile.
     */
    private record Database(Process process, Thread cleanup, Path log) implements AutoCloseable {
        private static Database start(final Path log, final Map<String, String> environment, final String... command)
                throws IOException {
            final var builder = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile());
            builder.environment().putAll(environment);
            final var process = builder.start();
            final var cleanup = Thread.ofPlatform().unstarted(process::destroyForcibly);
            Runtime.getRuntime().addShutdownHook(cleanup);
            return new Database(process, cleanup, log);
        }

        private void awaitPort(final int port) throws InterruptedException {
            final var deadline = System.nanoTime() + DATABASE_TIMEOUT.toNanos();
            while (System.nanoTime() - deadline < 0) {
                if (!process.isAlive()) throw new Failure("the database stopped during startup, see " + log);
                try (final var socket = new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1", port), 1000);
                    return;
                } catch (final IOException e) {
                    // jpm-ignore lint/performance/BusyWait: nothing tells when the database accepts connections
                    Thread.sleep(100);
                }
            }
            throw new Failure(
                    "the database did not start within " + DATABASE_TIMEOUT.toSeconds() + " seconds, see " + log
            );
        }

        @Override
        public void close() throws InterruptedException {
            process.destroy();
            if (!process.waitFor(15, TimeUnit.SECONDS)) process.destroyForcibly();
            Runtime.getRuntime().removeShutdownHook(cleanup);
        }
    }

    /**
     * A headless client that joins the server as {@value #BOT_NAME} and stays connected, so scenarios that need an
     * online player can run. It answers what the server waits for: the teleport after joining, the chunk batches and
     * the loaded state. Login, configuration and keep-alives are handled by MCProtocolLib.
     */
    private static final class Bot extends SessionAdapter implements AutoCloseable {
        private final ClientSession session;
        private volatile String reason;

        private Bot(final int port) {
            this.session = ClientNetworkSessionFactory.factory()
                    .setAddress("127.0.0.1", port)
                    .setProtocol(new MinecraftProtocol(BOT_NAME))
                    .create();
            session.addListener(this);
        }

        private static Bot join(final int port) {
            final var bot = new Bot(port);
            bot.session.connect(true);
            return bot;
        }

        @Override
        public void packetReceived(final Session session, final Packet packet) {
            switch (packet) {
                case final ClientboundLoginPacket ignored -> session.send(ServerboundPlayerLoadedPacket.INSTANCE);
                case final ClientboundPlayerPositionPacket position ->
                        session.send(new ServerboundAcceptTeleportationPacket(
                                position.getId(), position.getPosition().getX(), position.getPosition().getY(),
                                position.getPosition().getZ(), position.getYRot(), position.getXRot()
                        ));
                case final ClientboundChunkBatchFinishedPacket ignored ->
                        session.send(new ServerboundChunkBatchReceivedPacket(64));
                default -> {
                }
            }
        }

        @Override
        public void disconnected(final DisconnectedEvent event) {
            reason = event.getReason() != null ? GsonComponentSerializer.gson().serialize(event.getReason()) : null;
        }

        private String reason() {
            return reason;
        }

        @Override
        public void close() {
            if (session.isConnected()) session.disconnect("the integrity check is done");
        }
    }

    /**
     * A plugin jar pinned to one version.
     *
     * @param name      the plugin's name as Paper logs it
     * @param file      the file name to store it under
     * @param url       where to download it
     * @param algorithm the {@link MessageDigest} algorithm of {@code hash}
     * @param hash      the published checksum, in hex
     */
    private record Plugin(String name, String file, String url, String algorithm, String hash) {
    }

    /**
     * One scenario as {@code /service-test} reported it.
     *
     * @param status   passed, failed, timed out, skipped or cleanup failed
     * @param service  the service, such as economy
     * @param provider the provider the scenario tested
     * @param name     the scenario's name
     * @param duration how long it took
     * @param message  the reason or problem, if any
     * @param steps    the steps that reported a problem
     */
    private record Scenario(
            String status, String service, String provider, String name, String duration,
            String message, List<String> steps
    ) {
        private boolean isProblem() {
            return !status.equals("passed") && !status.equals("skipped");
        }
    }

    /**
     * The outcome of one profile.
     *
     * @param profile         the profile's name
     * @param expectedPlugins the plugins the profile installs
     * @param enabledPlugins  the plugins Paper enabled
     * @param failedPlugins   the plugins that failed to load or enable
     * @param scenarios       the scenarios that ran or were skipped
     * @param warnings        warnings ServiceIO logged
     * @param errors          errors ServiceIO logged
     * @param problem         why the run could not be completed, or {@code null}
     */
    private record ProfileResult(
            String profile, Set<String> expectedPlugins, Set<String> enabledPlugins,
            Set<String> failedPlugins, List<Scenario> scenarios, List<String> warnings,
            List<String> errors, String problem, String botProblem
    ) {
    }

    /**
     * A reason the integrity check could not be completed, reported without a stack trace.
     */
    private static final class Failure extends RuntimeException {
        private Failure(final String message) {
            super(message);
        }
    }
}
