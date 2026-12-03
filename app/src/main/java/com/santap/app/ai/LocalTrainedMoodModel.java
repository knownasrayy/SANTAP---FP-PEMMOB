package com.santap.app.ai;

import com.santap.app.ai.model.MoodAnalysisInput;
import com.santap.app.ai.model.ParsedMoodIntent;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mesin inferensi On-Device Machine Learning murni Java 11 (tanpa TFLite / library native)
 * yang memuat bobot TF-IDF + Multi-Task Logistic Regression hasil training di Kaggle
 * (app/src/main/assets/santap_trained_model.json).
 *
 * Berjalan 100% lokal (< 5 ms, 0 kuota API) dengan paritas matematis eksak terhadap scikit-learn.
 */
public class LocalTrainedMoodModel {

    private static final Pattern STRIP_NOISE = Pattern.compile("http\\S+|www\\.\\S+|@\\w+|#\\w+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9\\s]+");
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z0-9]{2,}");

    public static class Prediction {
        public final String emotion;
        public final float emotionConfidence;
        public final String foodTemp;
        public final float foodTempConfidence;
        public final String atmosphere;
        public final float atmosphereConfidence;
        public final boolean isHemat;
        public final float hematProbability;
        public final int matchedVocabTerms;

        public Prediction(
                String emotion,
                float emotionConfidence,
                String foodTemp,
                float foodTempConfidence,
                String atmosphere,
                float atmosphereConfidence,
                boolean isHemat,
                float hematProbability,
                int matchedVocabTerms
        ) {
            this.emotion = emotion;
            this.emotionConfidence = emotionConfidence;
            this.foodTemp = foodTemp;
            this.foodTempConfidence = foodTempConfidence;
            this.atmosphere = atmosphere;
            this.atmosphereConfidence = atmosphereConfidence;
            this.isHemat = isHemat;
            this.hematProbability = hematProbability;
            this.matchedVocabTerms = matchedVocabTerms;
        }
    }

    private static class LinearHead {
        final String[] classes;
        final double[] intercept;
        final double[][] weights;

        LinearHead(String[] classes, double[] intercept, double[][] weights) {
            this.classes = classes;
            this.intercept = intercept;
            this.weights = weights;
        }

        HeadResult predict(Map<Integer, Double> sparseVec) {
            double[] probs;
            if (weights.length == 1 && classes.length == 2) {
                double logit = intercept[0];
                for (Map.Entry<Integer, Double> entry : sparseVec.entrySet()) {
                    int idx = entry.getKey();
                    if (idx < weights[0].length) {
                        logit += weights[0][idx] * entry.getValue();
                    }
                }
                double p1 = 1.0 / (1.0 + Math.exp(-logit));
                probs = new double[]{1.0 - p1, p1};
            } else {
                double[] logits = new double[classes.length];
                double maxLogit = Double.NEGATIVE_INFINITY;
                for (int c = 0; c < classes.length; c++) {
                    double logit = intercept[c];
                    double[] row = weights[c];
                    for (Map.Entry<Integer, Double> entry : sparseVec.entrySet()) {
                        int idx = entry.getKey();
                        if (idx < row.length) {
                            logit += row[idx] * entry.getValue();
                        }
                    }
                    logits[c] = logit;
                    if (logit > maxLogit) {
                        maxLogit = logit;
                    }
                }
                probs = new double[classes.length];
                double sumExp = 0.0;
                for (int c = 0; c < classes.length; c++) {
                    probs[c] = Math.exp(logits[c] - maxLogit);
                    sumExp += probs[c];
                }
                for (int c = 0; c < classes.length; c++) {
                    probs[c] /= sumExp;
                }
            }

            int bestIdx = 0;
            for (int i = 1; i < probs.length; i++) {
                if (probs[i] > probs[bestIdx]) {
                    bestIdx = i;
                }
            }
            return new HeadResult(classes[bestIdx], (float) probs[bestIdx], probs);
        }
    }

    private static class HeadResult {
        final String label;
        final float confidence;
        final double[] probs;

        HeadResult(String label, float confidence, double[] probs) {
            this.label = label;
            this.confidence = confidence;
            this.probs = probs;
        }
    }

    private final String modelVersion;
    private final float confidenceThreshold;
    private final Map<String, String> slangMap;
    private final Map<String, Integer> vocab;
    private final double[] idf;
    private final LinearHead emotionHead;
    private final LinearHead foodTempHead;
    private final LinearHead atmosphereHead;
    private final LinearHead budgetHead;

    private LocalTrainedMoodModel(
            String modelVersion,
            float confidenceThreshold,
            Map<String, String> slangMap,
            Map<String, Integer> vocab,
            double[] idf,
            LinearHead emotionHead,
            LinearHead foodTempHead,
            LinearHead atmosphereHead,
            LinearHead budgetHead
    ) {
        this.modelVersion = modelVersion;
        this.confidenceThreshold = confidenceThreshold;
        this.slangMap = slangMap;
        this.vocab = vocab;
        this.idf = idf;
        this.emotionHead = emotionHead;
        this.foodTempHead = foodTempHead;
        this.atmosphereHead = atmosphereHead;
        this.budgetHead = budgetHead;
    }

    public String getModelVersion() {
        return modelVersion;
    }

    public float getConfidenceThreshold() {
        return confidenceThreshold;
    }

    public int getVocabSize() {
        return vocab.size();
    }

    /**
     * Memuat model terlatih dari InputStream (misal Context.getAssets().open("santap_trained_model.json")).
     */
    public static LocalTrainedMoodModel loadFromStream(InputStream is) throws IOException {
        if (is == null) {
            throw new IOException("InputStream model JSON null");
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) > 0) {
                sb.append(buf, 0, n);
            }
        }
        return loadFromJsonString(sb.toString());
    }

    @SuppressWarnings("unchecked")
    public static LocalTrainedMoodModel loadFromJsonString(String json) {
        Object rootObj = new MiniJsonParser(json).parseValue();
        if (!(rootObj instanceof Map)) {
            throw new IllegalArgumentException("Root JSON model bukan objek");
        }
        Map<String, Object> root = (Map<String, Object>) rootObj;

        String version = String.valueOf(root.getOrDefault("model_version", "santap-kaggle-tfidf-lr-v1.0"));
        float threshold = toFloat(root.get("confidence_threshold"), 0.65f);

        Map<String, String> slangMap = new HashMap<>();
        Object slangObj = root.get("slang_map");
        if (slangObj instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) slangObj).entrySet()) {
                slangMap.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }

        Map<String, Integer> vocab = new HashMap<>();
        Object vocabObj = root.get("vocab");
        if (vocabObj instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) vocabObj).entrySet()) {
                vocab.put(e.getKey(), ((Number) e.getValue()).intValue());
            }
        }

        double[] idf = toDoubleArray((List<Object>) root.get("idf"));
        LinearHead emotionHead = parseLinearHead((Map<String, Object>) root.get("emotion"));
        LinearHead foodTempHead = parseLinearHead((Map<String, Object>) root.get("food_temp"));
        LinearHead atmosphereHead = parseLinearHead((Map<String, Object>) root.get("atmosphere"));
        LinearHead budgetHead = parseLinearHead((Map<String, Object>) root.get("budget_hemat"));

        return new LocalTrainedMoodModel(
                version,
                threshold,
                slangMap,
                vocab,
                idf,
                emotionHead,
                foodTempHead,
                atmosphereHead,
                budgetHead
        );
    }

    /**
     * Normalisasi deterministik — identik 100% dengan preprocess_text() di Kaggle Notebook Python.
     */
    public String preprocessText(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String s = text.toLowerCase(Locale.ROOT);
        s = STRIP_NOISE.matcher(s).replaceAll(" ");
        s = s.replace("ber-ac", " ac ");
        s = NON_ALNUM.matcher(s).replaceAll(" ");

        String[] rawTokens = s.trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String tok : rawTokens) {
            if (tok.isEmpty()) continue;
            String mapped = slangMap.getOrDefault(tok, tok);
            if (mapped.length() >= 2) {
                if (out.length() > 0) out.append(' ');
                out.append(mapped);
            }
        }
        return out.toString();
    }

    /**
     * Menjalankan inferensi 4-head (Emotion, FoodTemp, Atmosphere, Budget) dalam 1 pass (< 5 ms).
     */
    public Prediction predict(String rawText) {
        String clean = preprocessText(rawText);
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN_PATTERN.matcher(clean);
        while (m.find()) {
            tokens.add(m.group());
        }

        Map<String, Integer> termFreq = new HashMap<>();
        for (int i = 0; i < tokens.size(); i++) {
            String uni = tokens.get(i);
            termFreq.put(uni, termFreq.getOrDefault(uni, 0) + 1);
            if (i + 1 < tokens.size()) {
                String bi = uni + " " + tokens.get(i + 1);
                termFreq.put(bi, termFreq.getOrDefault(bi, 0) + 1);
            }
        }

        Map<Integer, Double> sparseVec = new HashMap<>();
        double normSq = 0.0;
        for (Map.Entry<String, Integer> entry : termFreq.entrySet()) {
            Integer idx = vocab.get(entry.getKey());
            if (idx != null && idx >= 0 && idx < idf.length) {
                double val = (1.0 + Math.log(entry.getValue())) * idf[idx];
                sparseVec.put(idx, val);
                normSq += val * val;
            }
        }

        if (normSq > 0.0) {
            double invNorm = 1.0 / Math.sqrt(normSq);
            for (Map.Entry<Integer, Double> entry : sparseVec.entrySet()) {
                entry.setValue(entry.getValue() * invNorm);
            }
        }

        HeadResult emo = emotionHead.predict(sparseVec);
        HeadResult ft = foodTempHead.predict(sparseVec);
        HeadResult atm = atmosphereHead.predict(sparseVec);
        HeadResult bud = budgetHead.predict(sparseVec);

        boolean isHemat = "1".equals(bud.label);
        float hematProb = bud.probs.length >= 2 ? (float) bud.probs[1] : (isHemat ? bud.confidence : 1f - bud.confidence);

        return new Prediction(
                emo.label,
                emo.confidence,
                ft.label,
                ft.confidence,
                atm.label,
                atm.confidence,
                isHemat,
                hematProb,
                sparseVec.size()
        );
    }

    /**
     * Mengonversi hasil prediksi model lokal menjadi ParsedMoodIntent yang siap dipakai ContextFusionScorer.
     */
    public ParsedMoodIntent toParsedMoodIntent(
            Prediction pred,
            MoodAnalysisInput input,
            List<String> extraKeywords
    ) {
        int maxPrice = (pred.isHemat || "hemat".equals(pred.emotion)) ? 1 : 3;
        if (input != null && input.filterMaxPriceTier >= 1 && input.filterMaxPriceTier <= 3) {
            maxPrice = Math.min(maxPrice, input.filterMaxPriceTier);
        }

        String hint = String.format(
                Locale.ROOT,
                "Model ML Kaggle (%d%% yakin): mood %s, sajian %s%s",
                Math.round(pred.emotionConfidence * 100f),
                pred.emotion,
                pred.foodTemp,
                maxPrice == 1 ? ", hemat" : ""
        );

        return new ParsedMoodIntent(
                pred.emotion,
                pred.foodTemp,
                pred.atmosphere,
                maxPrice,
                ParsedMoodIntent.SOURCE_LOCAL_ML,
                pred.emotionConfidence,
                hint,
                extraKeywords
        );
    }

    @SuppressWarnings("unchecked")
    private static LinearHead parseLinearHead(Map<String, Object> headMap) {
        List<Object> classesObj = (List<Object>) headMap.get("classes");
        String[] classes = new String[classesObj.size()];
        for (int i = 0; i < classesObj.size(); i++) {
            classes[i] = String.valueOf(classesObj.get(i));
        }
        double[] intercept = toDoubleArray((List<Object>) headMap.get("intercept"));
        List<Object> weightsObj = (List<Object>) headMap.get("weights");
        double[][] weights = new double[weightsObj.size()][];
        for (int i = 0; i < weightsObj.size(); i++) {
            weights[i] = toDoubleArray((List<Object>) weightsObj.get(i));
        }
        return new LinearHead(classes, intercept, weights);
    }

    private static double[] toDoubleArray(List<Object> list) {
        double[] arr = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            arr[i] = ((Number) list.get(i)).doubleValue();
        }
        return arr;
    }

    private static float toFloat(Object obj, float fallback) {
        return obj instanceof Number ? ((Number) obj).floatValue() : fallback;
    }

    /**
     * Parser JSON murni Java 11 yang ringan untuk membaca santap_trained_model.json
     * tanpa bergantung pada org.json (Android) maupun Gson, sehingga lolos JVM unit test & Android APK.
     */
    private static final class MiniJsonParser {
        private final String src;
        private int pos;

        MiniJsonParser(String src) {
            this.src = src;
            this.pos = 0;
        }

        Object parseValue() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char c = src.charAt(pos);
            if (c == '{') return parseObject();
            if (c == '[') return parseArray();
            if (c == '"') return parseString();
            if (c == 't') { pos += 4; return Boolean.TRUE; }
            if (c == 'f') { pos += 5; return Boolean.FALSE; }
            if (c == 'n') { pos += 4; return null; }
            return parseNumber();
        }

        private Map<String, Object> parseObject() {
            Map<String, Object> map = new HashMap<>();
            pos++; // '{'
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (pos < src.length()) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                pos++; // ':'
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();
                char next = src.charAt(pos++);
                if (next == '}') break;
            }
            return map;
        }

        private List<Object> parseArray() {
            List<Object> list = new ArrayList<>();
            pos++; // '['
            skipWhitespace();
            if (pos < src.length() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (pos < src.length()) {
                list.add(parseValue());
                skipWhitespace();
                char next = src.charAt(pos++);
                if (next == ']') break;
            }
            return list;
        }

        private String parseString() {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\' && pos < src.length()) {
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            String hex = src.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                            break;
                        default: sb.append(esc); break;
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Number parseNumber() {
            int start = pos;
            boolean isFloat = false;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == '.' || c == 'e' || c == 'E') {
                    isFloat = true;
                    pos++;
                } else if ((c >= '0' && c <= '9') || c == '-' || c == '+') {
                    pos++;
                } else {
                    break;
                }
            }
            String numStr = src.substring(start, pos);
            return isFloat ? Double.parseDouble(numStr) : Long.parseLong(numStr);
        }

        private void skipWhitespace() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    pos++;
                } else {
                    break;
                }
            }
        }
    }
}
