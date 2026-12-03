package com.santap.app.ui.mood;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.santap.app.R;
import com.santap.app.data.model.Place;

import java.util.List;

public class PlaceRecommendationAdapter extends RecyclerView.Adapter<PlaceRecommendationAdapter.ViewHolder> {

    public interface OnPlaceClickListener {
        void onPlaceClick(Place place);
    }

    private final List<Place> items;
    private final OnPlaceClickListener listener;

    public PlaceRecommendationAdapter(List<Place> items, OnPlaceClickListener listener) {
        this.items = items != null ? new java.util.ArrayList<>(items) : new java.util.ArrayList<>();
        this.listener = listener;
    }

    public void submitPlaces(List<Place> newItems) {
        this.items.clear();
        if (newItems != null) {
            this.items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_place_recommendation, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Place place = items.get(position);
        holder.tvPlaceName.setText(place.getName());
        holder.tvPlaceMeta.setText(place.getCategory() + " • " + place.getFormattedDistance() + " • " + place.getPriceLabel());
        holder.tvScoreBadge.setText(place.getAiScore() + "%");
        holder.tvAiReason.setText("Alasan AI: " + place.getAiReason());

        int scoreColorRes;
        if (place.getAiScore() >= 75) {
            scoreColorRes = R.color.score_high;
        } else if (place.getAiScore() >= 50) {
            scoreColorRes = R.color.score_medium;
        } else {
            scoreColorRes = R.color.score_low;
        }
        holder.cardScoreBadge.setCardBackgroundColor(
                ContextCompat.getColor(holder.itemView.getContext(), scoreColorRes));

        holder.itemView.setOnClickListener(v -> listener.onPlaceClick(place));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvPlaceName;
        final TextView tvPlaceMeta;
        final TextView tvScoreBadge;
        final TextView tvAiReason;
        final MaterialCardView cardScoreBadge;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvPlaceName = itemView.findViewById(R.id.tvPlaceName);
            tvPlaceMeta = itemView.findViewById(R.id.tvPlaceMeta);
            tvScoreBadge = itemView.findViewById(R.id.tvScoreBadge);
            tvAiReason = itemView.findViewById(R.id.tvAiReason);
            cardScoreBadge = itemView.findViewById(R.id.cardScoreBadge);
        }
    }
}
