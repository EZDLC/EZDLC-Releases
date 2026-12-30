package ezdlc.command.impl;

import ezdlc.command.Command;
import ezdlc.countermine.combat.ml.AimDatasetStore;
import ezdlc.countermine.combat.ml.AimEpisode;
import ezdlc.countermine.combat.ml.NeuralModel;
import ezdlc.countermine.combat.ml.NeuralTrainer;
import ezdlc.countermine.combat.ml.MotionMatchEngine;
import ezdlc.countermine.combat.ml.NeuroTrainingSession;
import ezdlc.modules.impl.legit.AimRecorder;
import ezdlc.screens.neuro.NeuroVisualizerScreen;
import ezdlc.util.string.chat.ChatMessage;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public final class MlCommand extends Command {
    public MlCommand() {
        super("neuro", "Manage 3D neuro trainer, ML datasets, and neural model", "ml", "neural", "aimml");
    }

    @Override
    public void execute(String label, String[] args) {
        String action = args.length > 0 ? args[0].toLowerCase(Locale.US) : "status";
        switch (action) {
            case "status", "info" -> showStatus();
            case "train", "start" -> startMiniGame(args);
            case "pause", "unpause" -> togglePauseMiniGame();
            case "stop" -> stopMiniGame();
            case "fit" -> startTraining(args, false);
            case "finetune", "ft", "resume", "retrain" -> startTraining(args, true);
            case "test", "diag", "check", "eval" -> runSelfTest();
            case "ds", "dataset", "datasets" -> manageDatasets(args);
            case "view", "viz", "gui", "visual", "preview" -> openVisualizer();
            case "reload", "load" -> reloadAll();
            case "record", "rec" -> toggleRecord();
            case "clear" -> clearDataset(args);
            default -> showHelp();
        }
    }

    private void showStatus() {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        String activeName = store.getActiveDatasetName();
        List<AimEpisode> list = store.getEpisodes();
        int episodes = store.getEpisodeCount();
        int ticks = store.getTotalTickCount();
        int trainerCount = 0;
        Set<Long> sessionIds = new HashSet<>();
        for (AimEpisode ep : list) {
            if ("TRAINER".equals(ep.source) || "NEURO_TRAINER".equals(ep.gun)) {
                trainerCount++;
            }
            sessionIds.add(ep.sessionId > 0L ? ep.sessionId : ep.ts);
        }
        int liveCount = episodes - trainerCount;
        int sessions = sessionIds.size();

        NeuralModel model = store.getNeuralModel();
        AimRecorder rec = AimRecorder.getInstance();
        NeuroTrainingSession trainer = NeuroTrainingSession.getInstance();
        boolean recording = rec != null && rec.isState();

        sendInfo("Статус",
                Text.literal("тренажёр ").formatted(Formatting.GRAY)
                        .append(Text.literal(trainer.getHudSummary()).formatted(Formatting.WHITE))
                        .append(Text.literal(" · запись ").formatted(Formatting.GRAY))
                        .append(Text.literal(recording ? "вкл." : "выкл.").formatted(recording ? Formatting.GREEN : Formatting.DARK_GRAY))
                        .append(store.isTraining()
                                ? Text.literal(" · " + store.getTrainingStatus()).formatted(Formatting.AQUA)
                                : Text.empty())
                        .append(Text.literal(" · база ").formatted(Formatting.GRAY))
                        .append(Text.literal(activeName).formatted(Formatting.AQUA))
                        .append(Text.literal(" (" + episodes + " эп., " + ticks + " тиков · трен. "
                                + trainerCount + ", игра " + liveCount + ", сесс. " + sessions + ")").formatted(Formatting.GRAY))
                        .append(Text.literal(" · MM ").formatted(Formatting.GRAY))
                        .append(Text.literal(episodes >= MotionMatchEngine.MIN_EPISODES ? "готов" : "от " + MotionMatchEngine.MIN_EPISODES)
                                .formatted(episodes >= MotionMatchEngine.MIN_EPISODES ? Formatting.GREEN : Formatting.YELLOW)));
        if (episodes > 0 && (episodes < 80 || sessions < 2)) {
            sendWarn("Для стабильной работы лучше набрать от 80 эп. и хотя бы 2 захода (сейчас "
                    + episodes + " эп., " + sessions + " сесс.).");
        }
        if (model != null) {
            NeuralModel.ModelData d = model.getData();
            String reactInfo = d.reactionProfile != null
                    ? String.format(Locale.US, " · реакция %dмс, клик %dмс",
                    d.reactionProfile.medianMs, d.reactionProfile.shotConfirmMedianMs)
                    : "";
            String dsInfo = (d.trainedDatasets != null && d.trainedDatasets.length > 0)
                    ? " · [" + String.join(", ", d.trainedDatasets) + "]"
                    : "";
            sendOk(Text.empty()
                    .append(Text.literal("Модель v" + d.version + " ").formatted(Formatting.GREEN))
                    .append(Text.literal(String.format(Locale.US, "val %.4f", d.valLoss)).formatted(Formatting.WHITE))
                    .append(Text.literal(String.format(Locale.US, " (base %.4f) · %d эп. / %d сесс.%s%s",
                            d.baselineLoss, d.episodesTrained, d.sessionsTrained, dsInfo, reactInfo)).formatted(Formatting.GRAY)));
        } else {
            sendWarn("Модель ещё не обучена: набери от " + NeuralTrainer.MIN_EPISODES + " эп. через .neuro train и запусти .neuro fit.");
        }
    }

    private void startMiniGame(String[] args) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        int count = 0;
        NeuroTrainingSession.DrillFilter filter = NeuroTrainingSession.DrillFilter.MIX;
        String targetDs = null;

        for (int i = 1; i < args.length; i++) {
            String token = args[i];
            Integer parsed = tryParseInt(token);
            if (parsed != null) {
                count = Math.max(5, Math.min(2000, parsed));
                continue;
            }
            NeuroTrainingSession.DrillFilter parsedFilter = NeuroTrainingSession.parseFilter(token);
            if (parsedFilter != null) {
                filter = parsedFilter;
                continue;
            }
            targetDs = token;
        }

        if (targetDs != null && !store.setActiveDataset(targetDs)) {
            logDirect("Некорректное имя датасета (a-z, 0-9, _ , -): " + targetDs, Formatting.RED);
            return;
        }
        if (!NeuroTrainingSession.getInstance().start(count, filter)) {
            logDirect("Зайди в мир, чтобы запустить 3D-тренажёр.", Formatting.RED);
        }
    }

    private void togglePauseMiniGame() {
        NeuroTrainingSession trainer = NeuroTrainingSession.getInstance();
        if (!trainer.togglePause()) {
            logDirect("3D-тренажёр сейчас не запущен.", Formatting.RED);
            return;
        }
        logDirect(trainer.isPaused()
                ? "Тренажёр поставлен на паузу. Продолжить: .neuro pause"
                : "Тренажёр снят с паузы.", Formatting.YELLOW);
    }

    private void stopMiniGame() {
        NeuroTrainingSession trainer = NeuroTrainingSession.getInstance();
        if (!trainer.isActive()) {
            logDirect("3D-тренажёр сейчас не запущен.", Formatting.RED);
            return;
        }
        trainer.stop(true);
    }

    private void startTraining(String[] args, boolean fineTune) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        if (store.isTraining()) {
            logDirect("Обучение уже идёт: " + store.getTrainingStatus());
            return;
        }

        int epochs = NeuralTrainer.DEFAULT_MAX_EPOCHS;
        int dsStartIdx = 1;
        if (args.length >= 2) {
            Integer parsed = tryParseInt(args[1]);
            if (parsed != null) {
                epochs = Math.max(20, Math.min(400, parsed));
                dsStartIdx = 2;
            }
        }

        List<String> datasetNames = new ArrayList<>();
        if (args.length > dsStartIdx) {
            datasetNames.addAll(Arrays.asList(args).subList(dsStartIdx, args.length));
        }

        AimDatasetStore.DatasetSelection selection;
        try {
            selection = store.resolveSelection(datasetNames);
        } catch (IllegalArgumentException ex) {
            logDirect(ex.getMessage(), Formatting.RED);
            return;
        }

        int episodes = selection.episodes().size();
        String dsLabel = String.join(" + ", selection.names());
        if (episodes < NeuralTrainer.MIN_EPISODES) {
            logDirect("Мало данных в [" + dsLabel + "]: " + episodes + " эп. (минимум "
                    + NeuralTrainer.MIN_EPISODES + ", лучше " + NeuralTrainer.RECOMMENDED_EPISODES + "+).", Formatting.RED);
            return;
        }

        String modeLabel = fineTune ? "Дообучение" : "Обучение";
        boolean started = store.trainAsync(
                datasetNames,
                epochs,
                fineTune,
                null,
                summary -> runOnClient(() -> {
                    NeuralTrainer.DiagnosticReport diag = summary.diagnostics();
                    NeuroTrainingSession.getInstance().pushToast(
                            "READY",
                            dsLabel + " · val " + String.format(Locale.US, "%.4f", summary.valLoss())
                                    + (diag != null ? (" · " + diag.score() + "/100") : ""),
                            0xFF4ADE80,
                            4500L
                    );
                    boolean beat = summary.valLoss() < summary.baselineLoss();
                    sendOk(Text.empty()
                            .append(Text.literal(modeLabel + " готово ").formatted(Formatting.GREEN))
                            .append(Text.literal("(" + dsLabel + ", " + summary.epochsUsed() + " эпх.): ").formatted(Formatting.GRAY))
                            .append(Text.literal(String.format(Locale.US, "val %.4f", summary.valLoss())).formatted(beat ? Formatting.GREEN : Formatting.YELLOW))
                            .append(Text.literal(String.format(Locale.US, " / base %.4f · train %.4f", summary.baselineLoss(), summary.trainLoss())).formatted(Formatting.GRAY)));
                    if (!summary.splitBySession()) {
                        sendWarn("В выборке всего " + summary.sessions() + " сессия, для честной проверки запиши ещё 1-2 отдельных захода.");
                    }
                    if (diag != null) {
                        printDiagnostics(diag);
                    }
                    sendInfo("Готово", Text.literal("Модель сохранена · выбери ").formatted(Formatting.GRAY)
                            .append(Text.literal("Rotation Mode: Neural").formatted(Formatting.AQUA)));
                }),
                err -> runOnClient(() -> {
                    NeuroTrainingSession.getInstance().pushToast("ERR", err, 0xFFF43F5E, 4000L);
                    sendErr("Ошибка обучения: " + err);
                })
        );

        if (started) {
            sendInfo(modeLabel, Text.literal("запущено на ").formatted(Formatting.GRAY)
                    .append(Text.literal(dsLabel).formatted(Formatting.AQUA))
                    .append(Text.literal(" · " + episodes + " эп. (трен. " + selection.trainerEpisodes()
                            + ", игра " + selection.liveEpisodes() + "), " + selection.ticks()
                            + " тиков, " + selection.sessions() + " сесс., до " + epochs + " эпх.").formatted(Formatting.GRAY)));
            if (episodes < NeuralTrainer.RECOMMENDED_EPISODES) {
                sendWarn("Пока меньше " + NeuralTrainer.RECOMMENDED_EPISODES
                        + " эп. — позже дозапиши ещё и обнови через .neuro finetune.");
            }
        }
    }

    private void runSelfTest() {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        NeuralModel model = store.getNeuralModel();
        if (model == null) {
            sendErr("Модель ещё не обучена — сначала запусти .neuro fit.");
            return;
        }
        List<AimEpisode> eps = store.getMotionMatchEpisodes();
        if (eps == null || eps.isEmpty()) {
            eps = store.getEpisodes();
        }
        NeuralTrainer.DiagnosticReport diag = NeuralTrainer.evaluateModel(model, eps);
        printDiagnostics(diag);
        NeuroTrainingSession.getInstance().pushToast(
                "TEST",
                diag.grade() + " · " + diag.score() + "/100 · трек " + Math.round(diag.trackHitPct()) + "%",
                diag.score() >= 80 ? 0xFF4ADE80 : (diag.score() >= 65 ? 0xFFFBBF24 : 0xFFFB7185),
                3600L
        );
    }

    private void printDiagnostics(NeuralTrainer.DiagnosticReport diag) {
        Formatting gradeColor = diag.score() >= 85 ? Formatting.GREEN : (diag.score() >= 70 ? Formatting.YELLOW : Formatting.RED);
        sendStyled(Text.empty()
                .append(Text.literal("[TEST] ").formatted(Formatting.AQUA))
                .append(Text.literal(diag.grade() + " " + diag.score() + "/100").formatted(gradeColor))
                .append(Text.literal("  микро ").formatted(Formatting.GRAY))
                .append(Text.literal(Math.round(diag.microHitPct()) + "%").formatted(metricFmt(diag.microHitPct(), 85, 70)))
                .append(Text.literal(" · флики ").formatted(Formatting.GRAY))
                .append(Text.literal(Math.round(diag.flickHitPct()) + "%").formatted(metricFmt(diag.flickHitPct(), 88, 72)))
                .append(Text.literal(String.format(Locale.US, " (%.0fт, дуга %.2f)", diag.flickMedTicks(), diag.flickMedCurv())).formatted(Formatting.GRAY))
                .append(Text.literal(" · трек ").formatted(Formatting.GRAY))
                .append(Text.literal(Math.round(diag.trackHitPct()) + "%").formatted(metricFmt(diag.trackHitPct(), 82, 65)))
                .append(Text.literal(" · 180° ").formatted(Formatting.GRAY))
                .append(Text.literal(Math.round(diag.turnHitPct()) + "%").formatted(metricFmt(diag.turnHitPct(), 80, 60))));
        if (diag.recommendations().isEmpty()) {
            sendOk(Text.literal("Самотест: просадок нет, модель сбалансирована.").formatted(Formatting.GREEN));
        } else {
            for (String rec : diag.recommendations()) {
                sendWarn(rec);
            }
        }
    }

    private static Formatting metricFmt(double pct, double good, double mid) {
        return pct >= good ? Formatting.GREEN : (pct >= mid ? Formatting.YELLOW : Formatting.RED);
    }

    private void manageDatasets(String[] args) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.ensureLoaded();
        String sub = args.length >= 2 ? args[1].toLowerCase(Locale.US) : "list";
        switch (sub) {
            case "list", "ls" -> {
                List<AimDatasetStore.DatasetInfo> list = store.listDatasets();
                logDirect("Датасеты (" + list.size() + "):", Formatting.YELLOW);
                for (AimDatasetStore.DatasetInfo info : list) {
                    String prefix = info.active() ? "[активный] " : "           ";
                    logDirect(prefix + info.name() + ": " + info.episodes() + " эп., " + info.ticks()
                            + " тиков (тренажёр " + info.trainerEpisodes() + ", игра " + info.liveEpisodes()
                            + ", сесс. " + info.sessions() + ")",
                            info.active() ? Formatting.GREEN : Formatting.GRAY);
                }
            }
            case "use", "switch", "select", "create" -> {
                if (args.length < 3) {
                    logDirect("Укажи имя: .neuro ds use <name>", Formatting.RED);
                    return;
                }
                if (!store.setActiveDataset(args[2])) {
                    logDirect("Некорректное имя датасета (a-z, 0-9, _ , -): " + args[2], Formatting.RED);
                    return;
                }
                logDirect("Активный датасет: " + store.getActiveDatasetName()
                        + " (" + store.getEpisodeCount() + " эп., " + store.getTotalTickCount() + " тиков).",
                        Formatting.GREEN);
            }
            case "delete", "del", "rm" -> {
                if (args.length < 3) {
                    logDirect("Укажи имя: .neuro ds delete <name> confirm", Formatting.RED);
                    return;
                }
                if (args.length < 4 || !"confirm".equalsIgnoreCase(args[3])) {
                    logDirect("Подтверди удаление датасета '" + args[2] + "': .neuro ds delete " + args[2] + " confirm", Formatting.RED);
                    return;
                }
                String target = AimDatasetStore.sanitizeDatasetName(args[2]);
                if (target == null) {
                    logDirect("Некорректное имя датасета: " + args[2], Formatting.RED);
                    return;
                }
                boolean deleted = store.deleteDataset(target);
                logDirect(deleted
                        ? "Датасет '" + target + "' удалён."
                        : "Файл датасета '" + target + "' не найден.",
                        deleted ? Formatting.GREEN : Formatting.YELLOW);
            }
            default -> logDirect(".neuro ds list | use <name> | delete <name> confirm");
        }
    }

    private void reloadAll() {
        AimDatasetStore store = AimDatasetStore.getInstance();
        store.reload();
        logDirect("Данные перезагружены (активный " + store.getActiveDatasetName() + "): "
                + store.getEpisodeCount() + " эп., " + store.getTotalTickCount() + " тиков, всего датасетов "
                + store.listDatasets().size() + ", модель "
                + (store.hasNeuralModel() ? "загружена" : "отсутствует") + ".", Formatting.GREEN);
    }

    private void toggleRecord() {
        AimRecorder rec = AimRecorder.getInstance();
        if (rec == null) {
            logDirect("Модуль AimRecorder не найден", Formatting.RED);
            return;
        }
        rec.setState(!rec.isState());
    }

    private void clearDataset(String[] args) {
        if (args.length < 2 || !"confirm".equalsIgnoreCase(args[1])) {
            logDirect("Подтверди очистку активного датасета и модели: .neuro clear confirm", Formatting.RED);
            return;
        }
        AimDatasetStore store = AimDatasetStore.getInstance();
        String activeName = store.getActiveDatasetName();
        store.clearDataset();
        logDirect("Активный датасет '" + activeName + "' и модель очищены.", Formatting.GREEN);
    }

    private void showHelp() {
        sendInfo("Команды", Text.literal(".neuro ").formatted(Formatting.AQUA)
                .append(Text.literal("train [mix|flick|turn|strafe|track|micro|peek|vertical|close] [count] [ds]").formatted(Formatting.WHITE))
                .append(Text.literal(" | pause | stop | fit [ep] [ds|all] | finetune | test | view | ds <list|use|delete> | status | record | reload | clear confirm").formatted(Formatting.GRAY)));
    }

    private static void sendStyled(MutableText body) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.player != null) {
            client.player.sendMessage(
                    Text.empty()
                            .append(ChatMessage.brandmessage())
                            .append(Text.literal(" » ").formatted(Formatting.DARK_GRAY))
                            .append(body),
                    false
            );
        }
    }

    private static void sendInfo(String tag, MutableText body) {
        sendStyled(Text.empty().append(Text.literal("[" + tag + "] ").formatted(Formatting.AQUA)).append(body));
    }

    private static void sendOk(MutableText body) {
        sendStyled(Text.empty().append(Text.literal("[OK] ").formatted(Formatting.GREEN)).append(body));
    }

    private static void sendWarn(String message) {
        sendStyled(Text.empty()
                .append(Text.literal("[!] ").formatted(Formatting.GOLD))
                .append(Text.literal(message).formatted(Formatting.YELLOW)));
    }

    private static void sendErr(String message) {
        sendStyled(Text.empty()
                .append(Text.literal("[ERR] ").formatted(Formatting.RED))
                .append(Text.literal(message).formatted(Formatting.RED)));
    }

    private void openVisualizer() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        client.send(() -> client.setScreen(new NeuroVisualizerScreen()));
    }

    private static Integer tryParseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void runOnClient(Runnable task) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            client.execute(task);
        }
    }

    private static void showActionBar(String message) {
        runOnClient(() -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.inGameHud != null) {
                client.inGameHud.setOverlayMessage(Text.literal(message), false);
            }
        });
    }

    @Override
    public Stream<String> tabComplete(String label, String[] args) {
        AimDatasetStore store = AimDatasetStore.getInstance();
        if (args.length <= 1) {
            String prefix = args.length == 1 ? args[0].toLowerCase(Locale.US) : "";
            return Stream.of("train", "pause", "stop", "fit", "finetune", "test", "ds", "view", "status", "record", "reload", "clear")
                    .filter(s -> s.startsWith(prefix));
        }
        String sub = args[0].toLowerCase(Locale.US);
        String last = args[args.length - 1].toLowerCase(Locale.US);

        if ("ds".equals(sub) || "dataset".equals(sub) || "datasets".equals(sub)) {
            if (args.length == 2) {
                return Stream.of("list", "use", "delete").filter(s -> s.startsWith(last));
            }
            if (args.length == 3 && ("use".equalsIgnoreCase(args[1]) || "delete".equalsIgnoreCase(args[1]))) {
                return store.listDatasets().stream().map(AimDatasetStore.DatasetInfo::name).filter(s -> s.startsWith(last));
            }
            if (args.length == 4 && "delete".equalsIgnoreCase(args[1])) {
                return Stream.of("confirm").filter(s -> s.startsWith(last));
            }
            return Stream.empty();
        }

        if ("fit".equals(sub) || "finetune".equals(sub) || "ft".equals(sub) || "resume".equals(sub) || "retrain".equals(sub)) {
            return Stream.concat(
                    Stream.of("all"),
                    store.listDatasets().stream().map(AimDatasetStore.DatasetInfo::name)
            ).filter(s -> s.startsWith(last));
        }

        if ("train".equals(sub) || "start".equals(sub)) {
            return Stream.concat(
                    Stream.of("mix", "flick", "turn", "strafe", "track", "micro", "peek", "vertical", "close"),
                    store.listDatasets().stream().map(AimDatasetStore.DatasetInfo::name)
            ).filter(s -> s.startsWith(last));
        }

        if (args.length == 2 && "clear".equals(sub)) {
            return Stream.of("confirm").filter(s -> s.startsWith(last));
        }
        return Stream.empty();
    }
}
