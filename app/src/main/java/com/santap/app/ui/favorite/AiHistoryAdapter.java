package com.santap.app.ui.favorite;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.santap.app.R;
import com.santap.app.data.model.AiHistoryItem;

import java.util.List;

public class AiHistoryAdapter extends RecyclerView.Adapter<AiHistoryAdapter.ViewHolder> {

    private final List<AiHistoryItem> items;

    public AiHistoryAdapter(List<AiHistoryItem> items) {
        this.items = items;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_ai_history, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        AiHistoryItem item = items.get(position);
        holder.tvHistoryTime.setText(item.getTimestampLabel());
        holder.tvHistoryScore.setText("Skor " + item.getTopScore() + "%");
        holder.tvHistoryMood.setText(item.getMoodInput());
        holder.tvHistoryContext.setText(item.getWeatherContext());
        holder.tvHistoryTopPlace.setText("Pilihan #1: " + item.getTopRecommendation());
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvHistoryTime;
        final TextView tvHistoryScore;
        final TextView tvHistoryMood;
        final TextView tvHistoryContext;
        final TextView tvHistoryTopPlace;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvHistoryTime = itemView.findViewById(R.id.tvHistoryTime);
            tvHistoryScore = itemView.findViewById(R.id.tvHistoryScore);
            tvHistoryMood = itemView.findViewById(R.id.tvHistoryMood);
            tvHistoryContext = itemView.findViewById(R.id.tvHistoryContext);
            tvHistoryTopPlace = itemView.findViewById(R.id.tvHistoryTopPlace);
        }
    }
}
