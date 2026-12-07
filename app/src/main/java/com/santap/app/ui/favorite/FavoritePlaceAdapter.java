package com.santap.app.ui.favorite;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.santap.app.R;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.PlacePhotoResolver;

import java.util.List;

public class FavoritePlaceAdapter extends RecyclerView.Adapter<FavoritePlaceAdapter.ViewHolder> {

    public interface OnFavoriteActionListener {
        void onRemoveFavorite(Place place);
        void onEditVibeTags(Place place);
        void onOpenDetail(Place place);
    }

    private final List<Place> items;
    private final OnFavoriteActionListener listener;

    public FavoritePlaceAdapter(List<Place> items, OnFavoriteActionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_favorite_place, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Place place = items.get(position);
        Context ctx = holder.itemView.getContext();
        if (holder.ivFavPhoto != null) {
            holder.ivFavPhoto.setImageResource(PlacePhotoResolver.resolvePhotoRes(place));
        }
        if (holder.tvFavScore != null && holder.cardFavScore != null) {
            int score = place.getAiScore();
            holder.tvFavScore.setText("✦ " + score + "% Cocok");
            int colorRes = score >= 75 ? R.color.score_high
                    : (score >= 50 ? R.color.score_medium : R.color.score_low);
            holder.cardFavScore.setCardBackgroundColor(ContextCompat.getColor(ctx, colorRes));
        }

        holder.tvFavName.setText(place.getName());
        holder.tvFavMeta.setText(place.getCategory() + " • " + place.getAddress());

        String tagsText = place.getVibeTags().isEmpty()
                ? "Belum ada tag suasana"
                : "Tag Suasana: " + TextUtils.join(" • ", place.getVibeTags());
        holder.tvFavTags.setText(tagsText);

        holder.btnRemoveFav.setOnClickListener(v -> listener.onRemoveFavorite(place));
        holder.btnAddVibeTag.setOnClickListener(v -> listener.onEditVibeTags(place));
        holder.itemView.setOnClickListener(v -> listener.onOpenDetail(place));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivFavPhoto;
        final MaterialCardView cardFavScore;
        final TextView tvFavScore;
        final TextView tvFavName;
        final TextView tvFavMeta;
        final TextView tvFavTags;
        final ImageButton btnRemoveFav;
        final MaterialButton btnAddVibeTag;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivFavPhoto = itemView.findViewById(R.id.ivFavPhoto);
            cardFavScore = itemView.findViewById(R.id.cardFavScore);
            tvFavScore = itemView.findViewById(R.id.tvFavScore);
            tvFavName = itemView.findViewById(R.id.tvFavName);
            tvFavMeta = itemView.findViewById(R.id.tvFavMeta);
            tvFavTags = itemView.findViewById(R.id.tvFavTags);
            btnRemoveFav = itemView.findViewById(R.id.btnRemoveFav);
            btnAddVibeTag = itemView.findViewById(R.id.btnAddVibeTag);
        }
    }
}
