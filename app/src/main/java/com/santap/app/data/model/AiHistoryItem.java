package com.santap.app.data.model;

public class AiHistoryItem {
    private final String timestampLabel;
    private final String moodInput;
    private final String weatherContext;
    private final String topRecommendation;
    private final int topScore;

    public AiHistoryItem(String timestampLabel, String moodInput, String weatherContext,
                         String topRecommendation, int topScore) {
        this.timestampLabel = timestampLabel;
        this.moodInput = moodInput;
        this.weatherContext = weatherContext;
        this.topRecommendation = topRecommendation;
        this.topScore = topScore;
    }

    public String getTimestampLabel() { return timestampLabel; }
    public String getMoodInput() { return moodInput; }
    public String getWeatherContext() { return weatherContext; }
    public String getTopRecommendation() { return topRecommendation; }
    public int getTopScore() { return topScore; }
}
