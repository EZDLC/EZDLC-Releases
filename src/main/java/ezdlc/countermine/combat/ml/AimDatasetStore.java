package ezdlc.countermine.combat.ml;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import ezdlc.util.config.impl.ConfigPath;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class AimDatasetStore {
    public static final String DEFAULT_DATASET = "default";

    public record DatasetInfo(
            String name,
            int episodes,
            int ticks,
            int trainerEpisodes,
            int liveEpisodes,
            int sessions,
            boolean active
    ) {
    }

    public record DatasetSelection(
            List<String> names,
            List<AimEpisode> episodes,
            int ticks,
            int trainerEpisodes,
            int liveEpisodes,
            int sessions
    ) {
    }

    private static final AimDatasetStore INSTANCE = new AimDatasetStore();
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Pattern DATASET_NAME_PATTERN = Pattern.compile("[a-z0-9_-]{1,32}");

    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "EZDLC-ML-IO");
        t.setDaemon(true);
        return t;
    });

    private final ExecutorService trainExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "EZDLC-ML-Train");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean loaded = new AtomicBoolean(false);
    private final AtomicBoolean training = new AtomicBoolean(false);
    private volatile String activeDataset = DEFAULT_DATASET;
    private volatile List<AimEpisode> episodes = Collections.emptyList();
    private volatile List<AimEpisode> trainedEpisodes = Collections.emptyList();
    private volatile NeuralModel neuralModel = null;
    private volatile int totalTicks = 0;
    private volatile String trainingStatus = "";
    private volatile String trainingLabel = "";
    private volatile int trainingEpoch = 0;
    private volatile int trainingMaxEpochs = 0;
    private volatile double trainingValLoss = 0.0;
    private volatile double trainingBestLoss = 0.0;
    private volatile String lastTrainError = null;

    private AimDatasetStore() {
    }

    public static AimDatasetStore getInstance() {
        return INSTANCE;
    }

    public static String sanitizeDatasetName(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toLowerCase(Locale.US);
        if (trimmed.isEmpty() || "all".equals(trimmed) || !DATASET_NAME_PATTERN.matcher(trimmed).matches()) {
            return null;
        }
        return trimmed;
    }

    public static Path getMlDirectory() {
        return ConfigPath.getRootDirectory().resolve("ml");
    }

    public static Path getDatasetsDirectory() {
        return getMlDirectory().resolve("datasets");
    }

    public static Path getDatasetFile(String name) {
        String clean = sanitizeDatasetName(name);
        if (clean == null || DEFAULT_DATASET.equals(clean)) {
            return getDatasetsDirectory().resolve("aim_dataset.jsonl");
        }
        return getDatasetsDirectory().resolve(clean + ".jsonl");
    }

    public static Path getActiveDatasetFile() {
        return getMlDirectory().resolve("active_dataset.txt");
    }

    public Path getDatasetFile() {
        return getDatasetFile(activeDataset);
    }

    public String getActiveDatasetName() {
        ensureLoaded();
        return activeDataset;
    }

    public static Path getModelFile() {
        return getMlDirectory().resolve("models").resolve("aim_model.json");
    }

    public void ensureLoaded() {
        if (loaded.compareAndSet(false, true)) {
            reload();
        }
    }

    public synchronized void reload() {
        loaded.set(true);
        String savedActive = readSavedActiveDataset();
        if (savedActive != null) {
            activeDataset = savedActive;
        }
        loadActiveDatasetEpisodes();
        this.neuralModel = NeuralModel.load(getModelFile());
        refreshTrainedEpisodes();
    }

    private void refreshTrainedEpisodes() {
        NeuralModel m = this.neuralModel;
        if (m == null || m.getData() == null || m.getData().trainedDatasets == null || m.getData().trainedDatasets.length == 0) {
            this.trainedEpisodes = Collections.emptyList();
            return;
        }
        try {
            this.trainedEpisodes = resolveSelection(Arrays.asList(m.getData().trainedDatasets)).episodes();
        } catch (IllegalArgumentException ex) {
            this.trainedEpisodes = Collections.emptyList();
        }
    }

    public synchronized boolean setActiveDataset(String rawName) {
        ensureLoaded();
        String clean = sanitizeDatasetName(rawName);
        if (clean == null) {
            return false;
        }
        activeDataset = clean;
        saveActiveDatasetName(clean);
        loadActiveDatasetEpisodes();
        return true;
    }

    private void loadActiveDatasetEpisodes() {
        List<AimEpisode> loadedEpisodes = readEpisodesFromDisk(getDatasetFile(activeDataset));
        this.episodes = Collections.unmodifiableList(loadedEpisodes);
        this.totalTicks = countTicks(loadedEpisodes);
    }

    private static String readSavedActiveDataset() {
        Path activeFile = getActiveDatasetFile();
        if (!Files.exists(activeFile)) {
            return null;
        }
        try {
            return sanitizeDatasetName(Files.readString(activeFile, StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            return null;
        }
    }

    private static void saveActiveDatasetName(String name) {
        Path activeFile = getActiveDatasetFile();
        try {
            Path parent = activeFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(activeFile, name, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    public List<DatasetInfo> listDatasets() {
        ensureLoaded();
        Set<String> names = collectAllDatasetNames();
        List<DatasetInfo> out = new ArrayList<>(names.size());
        for (String name : names) {
            List<AimEpisode> list = name.equals(activeDataset)
                    ? episodes
                    : readEpisodesFromDisk(getDatasetFile(name));
            out.add(buildInfo(name, list, name.equals(activeDataset)));
        }
        out.sort(Comparator.comparing(DatasetInfo::active).reversed().thenComparing(DatasetInfo::name));
        return out;
    }

    public DatasetSelection resolveSelection(List<String> requestedNames) {
        ensureLoaded();
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        if (requestedNames == null || requestedNames.isEmpty()) {
            selected.add(activeDataset);
        } else {
            boolean useAll = false;
            for (String raw : requestedNames) {
                if (raw != null && "all".equalsIgnoreCase(raw.trim())) {
                    useAll = true;
                    break;
                }
            }
            if (useAll) {
                selected.addAll(collectAllDatasetNames());
            } else {
                for (String raw : requestedNames) {
                    String clean = sanitizeDatasetName(raw);
                    if (clean == null) {
                        throw new IllegalArgumentException("Некорректное имя датасета: " + raw);
                    }
                    selected.add(clean);
                }
            }
        }
        if (selected.isEmpty()) {
            selected.add(activeDataset);
        }

        List<AimEpisode> combined = new ArrayList<>();
        for (String name : selected) {
            if (name.equals(activeDataset)) {
                combined.addAll(episodes);
            } else {
                combined.addAll(readEpisodesFromDisk(getDatasetFile(name)));
            }
        }
        DatasetInfo summary = buildInfo("", combined, false);
        return new DatasetSelection(
                List.copyOf(selected),
                Collections.unmodifiableList(combined),
                summary.ticks(),
                summary.trainerEpisodes(),
                summary.liveEpisodes(),
                summary.sessions()
        );
    }

    private Set<String> collectAllDatasetNames() {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        Path dir = getDatasetsDirectory();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile).forEach(p -> {
                    String fileName = p.getFileName().toString();
                    if (!fileName.endsWith(".jsonl")) {
                        return;
                    }
                    String mapped = "aim_dataset.jsonl".equals(fileName)
                            ? DEFAULT_DATASET
                            : sanitizeDatasetName(fileName.substring(0, fileName.length() - 6));
                    if (mapped != null) {
                        names.add(mapped);
                    }
                });
            } catch (IOException ignored) {
            }
        }
        names.add(activeDataset);
        return names;
    }

    private static DatasetInfo buildInfo(String name, List<AimEpisode> list, boolean active) {
        int ticks = 0;
        int trainer = 0;
        Set<Long> sessions = new HashSet<>();
        for (AimEpisode ep : list) {
            if (ep == null) {
                continue;
            }
            if (ep.ticks != null) {
                ticks += ep.ticks.size();
            }
            if ("TRAINER".equals(ep.source) || "NEURO_TRAINER".equals(ep.gun)) {
                trainer++;
            }
            sessions.add(ep.sessionId > 0L ? ep.sessionId : ep.ts);
        }
        int total = list.size();
        return new DatasetInfo(name, total, ticks, trainer, total - trainer, sessions.size(), active);
    }

    private static int countTicks(List<AimEpisode> list) {
        int tickCount = 0;
        for (AimEpisode ep : list) {
            if (ep != null && ep.ticks != null) {
                tickCount += ep.ticks.size();
            }
        }
        return tickCount;
    }

    public boolean isTraining() {
        return training.get();
    }

    public String getTrainingStatus() {
        return trainingStatus;
    }

    public String getTrainingLabel() {
        return trainingLabel;
    }

    public int getTrainingEpoch() {
        return trainingEpoch;
    }

    public int getTrainingMaxEpochs() {
        return trainingMaxEpochs;
    }

    public double getTrainingValLoss() {
        return trainingValLoss;
    }

    public double getTrainingBestLoss() {
        return trainingBestLoss;
    }

    public String getLastTrainError() {
        return lastTrainError;
    }

    public boolean trainAsync(
            int maxEpochs,
            Consumer<NeuralTrainer.TrainSummary> onSuccess,
            Consumer<String> onError
    ) {
        return trainAsync(null, maxEpochs, false, null, onSuccess, onError);
    }

    public boolean trainAsync(
            List<String> datasetNames,
            int maxEpochs,
            boolean fineTune,
            Consumer<String> onProgress,
            Consumer<NeuralTrainer.TrainSummary> onSuccess,
            Consumer<String> onError
    ) {
        ensureLoaded();
        DatasetSelection selection;
        try {
            selection = resolveSelection(datasetNames);
        } catch (IllegalArgumentException ex) {
            if (onError != null) {
                onError.accept(ex.getMessage());
            }
            return false;
        }
        if (selection.episodes().size() < NeuralTrainer.MIN_EPISODES) {
            if (onError != null) {
                onError.accept("Мало данных для обучения: " + selection.episodes().size()
                        + " эп. (минимум " + NeuralTrainer.MIN_EPISODES + ").");
            }
            return false;
        }
        NeuralModel baseModel = fineTune ? neuralModel : null;
        if (fineTune && !isCompatibleModel(baseModel)) {
            if (onError != null) {
                onError.accept("Нет совместимой модели для дообучения, сначала запусти .neuro fit.");
            }
            return false;
        }
        if (!training.compareAndSet(false, true)) {
            return false;
        }

        lastTrainError = null;
        trainingLabel = (fineTune ? "Дообучение" : "Обучение") + " · " + String.join("+", selection.names());
        trainingEpoch = 0;
        trainingMaxEpochs = maxEpochs <= 0 ? NeuralTrainer.DEFAULT_MAX_EPOCHS : maxEpochs;
        trainingValLoss = 0.0;
        trainingBestLoss = 0.0;
        trainingStatus = "подготовка датасета...";
        List<AimEpisode> snapshot = new ArrayList<>(selection.episodes());
        String[] datasetArray = selection.names().toArray(new String[0]);

        trainExecutor.submit(() -> {
            try {
                NeuralTrainer.ProgressListener listener = (epoch, max, valLoss, bestLoss) -> {
                    trainingEpoch = epoch;
                    trainingMaxEpochs = max;
                    trainingValLoss = valLoss;
                    trainingBestLoss = bestLoss;
                    String status = String.format(Locale.US, "эпоха %d/%d, val %.4f, best %.4f", epoch, max, valLoss, bestLoss);
                    trainingStatus = status;
                    if (onProgress != null && (epoch == 1 || epoch % 5 == 0)) {
                        onProgress.accept(status);
                    }
                };
                NeuralTrainer.TrainSummary summary = fineTune
                        ? NeuralTrainer.fineTune(baseModel, snapshot, maxEpochs, listener)
                        : NeuralTrainer.train(snapshot, maxEpochs, listener);
                summary.model().getData().trainedDatasets = datasetArray;
                summary.model().save(getModelFile());
                neuralModel = summary.model();
                trainedEpisodes = Collections.unmodifiableList(snapshot);
                trainingStatus = "готово";
                if (onSuccess != null) {
                    onSuccess.accept(summary);
                }
            } catch (Throwable ex) {
                String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                lastTrainError = msg;
                trainingStatus = "ошибка: " + msg;
                if (onError != null) {
                    onError.accept(msg);
                }
            } finally {
                training.set(false);
            }
        });
        return true;
    }

    private static boolean isCompatibleModel(NeuralModel model) {
        if (model == null || model.getData() == null) {
            return false;
        }
        NeuralModel.ModelData d = model.getData();
        return d.version == NeuralModel.VERSION
                && d.inputs == NeuralModel.INPUTS
                && d.hidden == NeuralModel.HIDDEN
                && d.bins == NeuralModel.BINS;
    }

    public void appendEpisode(AimEpisode episode) {
        if (episode == null || episode.ticks == null || episode.ticks.size() < 6) {
            return;
        }
        ensureLoaded();
        List<AimEpisode> next = new ArrayList<>(episodes.size() + 1);
        next.addAll(episodes);
        next.add(episode);
        episodes = Collections.unmodifiableList(next);
        totalTicks += episode.ticks.size();

        String line = GSON.toJson(episode);
        Path target = getDatasetFile(activeDataset);
        ioExecutor.submit(() -> {
            try {
                Path parent = target.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (BufferedWriter writer = Files.newBufferedWriter(
                        target,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND
                )) {
                    writer.write(line);
                    writer.newLine();
                }
            } catch (IOException ignored) {
            }
        });
    }

    public synchronized boolean clearDataset() {
        ensureLoaded();
        episodes = Collections.emptyList();
        trainedEpisodes = Collections.emptyList();
        totalTicks = 0;
        neuralModel = null;
        try {
            Files.deleteIfExists(getModelFile());
        } catch (IOException ignored) {
        }
        try {
            return Files.deleteIfExists(getDatasetFile(activeDataset));
        } catch (IOException e) {
            return false;
        }
    }

    public synchronized boolean deleteDataset(String rawName) {
        ensureLoaded();
        String clean = sanitizeDatasetName(rawName);
        if (clean == null) {
            return false;
        }
        if (clean.equals(activeDataset)) {
            episodes = Collections.emptyList();
            totalTicks = 0;
        }
        try {
            boolean deleted = Files.deleteIfExists(getDatasetFile(clean));
            refreshTrainedEpisodes();
            return deleted;
        } catch (IOException e) {
            return false;
        }
    }

    public List<AimEpisode> getEpisodes() {
        ensureLoaded();
        return episodes;
    }

    public List<AimEpisode> getMotionMatchEpisodes() {
        ensureLoaded();
        if (episodes.size() >= MotionMatchEngine.MIN_EPISODES) {
            return episodes;
        }
        if (trainedEpisodes.size() >= MotionMatchEngine.MIN_EPISODES) {
            return trainedEpisodes;
        }
        return episodes;
    }

    public NeuralModel getNeuralModel() {
        ensureLoaded();
        return neuralModel;
    }

    public int getEpisodeCount() {
        ensureLoaded();
        return episodes.size();
    }

    public int getTotalTickCount() {
        ensureLoaded();
        return totalTicks;
    }

    public boolean hasNeuralModel() {
        ensureLoaded();
        return neuralModel != null;
    }

    public static List<AimEpisode> readEpisodesFromDisk(Path path) {
        List<AimEpisode> out = new ArrayList<>();
        if (path == null || !Files.exists(path)) {
            return out;
        }
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                try {
                    AimEpisode ep = GSON.fromJson(trimmed, AimEpisode.class);
                    if (ep != null && ep.ticks != null && ep.ticks.size() >= 6) {
                        out.add(ep);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }
}
