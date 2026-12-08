package com.santap.app.ui.mood;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.santap.app.R;
import com.santap.app.data.model.Place;
import com.santap.app.ui.common.MoodVisualPalette;
import com.santap.app.ui.common.PlacePhotoResolver;
import com.santap.app.ui.common.SantapMotion;

import java.util.List;

public class PlaceRecommendationAdapter extends RecyclerView.Adapter<PlaceRecommendationAdapter.ViewHolder> {

    public interface OnPlaceClickListener {
        void onPlaceClick(Place place);
    }

    public interface OnFavoriteToggleListener {
        void onFavoriteToggle(Place place);
    }

    private final List<Place> items;
    private final OnPlaceClickListener listener;
    @Nullable
    private final OnFavoriteToggleListener favoriteListener;
    private int lastAnimatedPosition = -1;
    private String activeMood = "Lelah";

    public PlaceRecommendationAdapter(List<Place> items, OnPlaceClickListener listener) {
        this(items, listener, null);
    }

    public PlaceRecommendationAdapter(
            List<Place> items,
            OnPlaceClickListener listener,
            @Nullable OnFavoriteToggleListener favoriteListener
    ) {
        this.items = items != null ? new java.util.ArrayList<>(items) : new java.util.ArrayList<>();
        this.listener = listener;
        this.favoriteListener = favoriteListener;
    }

    public void setActiveMood(@Nullable String mood) {
        String next = (mood != null && !mood.trim().isEmpty()) ? mood.trim() : "Lelah";
        if (!next.equalsIgnoreCase(this.activeMood)) {
            this.activeMood = next;
            notifyDataSetChanged();
        }
    }

    public void submitPlaces(List<Place> newItems) {
        this.items.clear();
        if (newItems != null) {
            this.items.addAll(newItems);
        }
        this.lastAnimatedPosition = -1;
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
        Context ctx = holder.itemView.getContext();
        boolean isNight = (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        MoodVisualPalette.PaletteSpec palette = MoodVisualPalette.forMood(activeMood, isNight);

        if (holder.ivPlacePhoto != null) {
            holder.ivPlacePhoto.setImageResource(PlacePhotoResolver.resolvePhotoRes(place));
        }
        if (holder.tvPlacePhotoTag != null) {
            String envLabel = place.isHasAc() ? "Indoor AC" : (place.isIndoor() ? "Indoor" : "Outdoor");
            holder.tvPlacePhotoTag.setText("● Buka • " + envLabel);
        }

        holder.tvPlaceName.setText(place.getName());
        holder.tvPlaceMeta.setText(place.getCategory() + " • " + place.getFormattedDistance() + " • " + place.getPriceLabel());
        holder.tvScoreBadge.setText("✦ " + place.getAiScore() + "% Cocok");
        holder.tvAiReason.setText("Alasan AI: " + place.getAiReason());

        int scoreColor;
        if (place.getAiScore() >= 75) {
            scoreColor = palette.mode == MoodVisualPalette.ThemeMode.CALM
                    ? palette.accentColor
                    : ContextCompat.getColor(ctx, R.color.score_high);
        } else if (place.getAiScore() >= 50) {
            scoreColor = ContextCompat.getColor(ctx, R.color.score_medium);
        } else {
            scoreColor = ContextCompat.getColor(ctx, R.color.score_low);
        }
        holder.cardScoreBadge.setCardBackgroundColor(scoreColor);

        if (holder.ivAiReasonIcon != null) {
            holder.ivAiReasonIcon.setImageTintList(ColorStateList.valueOf(palette.accentColor));
        }
        holder.itemView.setOnClickListener(v -> {
            SantapMotion.animateSelectionPop(holder.itemView);
            listener.onPlaceClick(place);
        });
        if (holder.btnCardDetail != null) {
            holder.btnCardDetail.setBackgroundTintList(ColorStateList.valueOf(palette.accentSoftColor));
            holder.btnCardDetail.setTextColor(palette.accentColor);
            holder.btnCardDetail.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(holder.btnCardDetail);
                listener.onPlaceClick(place);
            });
        }
        if (holder.btnCardFavorite != null) {
            bindFavoriteButton(holder.btnCardFavorite, place.isFavorite(), palette);
            holder.btnCardFavorite.setOnClickListener(v -> {
                SantapMotion.animateSelectionPop(holder.btnCardFavorite);
                if (favoriteListener != null) {
                    favoriteListener.onFavoriteToggle(place);
                    bindFavoriteButton(holder.btnCardFavorite, place.isFavorite(), palette);
                }
            });
        }

        int adapterPos = holder.getBindingAdapterPosition();
        int animPos = adapterPos >= 0 ? adapterPos : position;
        if (animPos > lastAnimatedPosition && animPos <= SantapMotion.MAX_STAGGER_INDEX) {
            SantapMotion.animateListItemEntrance(holder.itemView, animPos);
            lastAnimatedPosition = animPos;
        } else {
            holder.itemView.animate().cancel();
            holder.itemView.setAlpha(1f);
            holder.itemView.setTranslationY(0f);
        }
    }

    private void bindFavoriteButton(MaterialButton button, boolean isFav, MoodVisualPalette.PaletteSpec palette) {
        Context ctx = button.getContext();
        int surface = ContextCompat.getColor(ctx, R.color.santap_surface);
        int muted = ContextCompat.getColor(ctx, R.color.santap_text_muted);
        int border = ContextCompat.getColor(ctx, R.color.santap_border);
        button.setBackgroundTintList(ColorStateList.valueOf(isFav ? palette.accentSoftColor : surface));
        button.setStrokeColor(ColorStateList.valueOf(isFav ? palette.accentColor : border));
        button.setIconTint(ColorStateList.valueOf(isFav ? palette.accentColor : muted));
        button.setContentDescription(isFav ? "Hapus dari Favorit" : "Simpan ke Favorit");
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivPlacePhoto;
        final TextView tvPlacePhotoTag;
        final TextView tvPlaceName;
        final TextView tvPlaceMeta;
        final TextView tvScoreBadge;
        final TextView tvAiReason;
        final ImageView ivAiReasonIcon;
        final MaterialCardView cardScoreBadge;
        final MaterialButton btnCardDetail;
        final MaterialButton btnCardFavorite;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPlacePhoto = itemView.findViewById(R.id.ivPlacePhoto);
            tvPlacePhotoTag = itemView.findViewById(R.id.tvPlacePhotoTag);
            tvPlaceName = itemView.findViewById(R.id.tvPlaceName);
            tvPlaceMeta = itemView.findViewById(R.id.tvPlaceMeta);
            tvScoreBadge = itemView.findViewById(R.id.tvScoreBadge);
            tvAiReason = itemView.findViewById(R.id.tvAiReason);
            ivAiReasonIcon = itemView.findViewById(R.id.ivAiReasonIcon);
            cardScoreBadge = itemView.findViewById(R.id.cardScoreBadge);
            btnCardDetail = itemView.findViewById(R.id.btnCardDetail);
            btnCardFavorite = itemView.findViewById(R.id.btnCardFavorite);
        }
    }
}
