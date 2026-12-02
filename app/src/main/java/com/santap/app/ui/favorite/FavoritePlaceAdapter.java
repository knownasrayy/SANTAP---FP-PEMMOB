package com.santap.app.ui.favorite;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.santap.app.R;
import com.santap.app.data.model.Place;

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
        final TextView tvFavName;
        final TextView tvFavMeta;
        final TextView tvFavTags;
        final ImageButton btnRemoveFav;
        final MaterialButton btnAddVibeTag;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFavName = itemView.findViewById(R.id.tvFavName);
            tvFavMeta = itemView.findViewById(R.id.tvFavMeta);
            tvFavTags = itemView.findViewById(R.id.tvFavTags);
            btnRemoveFav = itemView.findViewById(R.id.btnRemoveFav);
            btnAddVibeTag = itemView.findViewById(R.id.btnAddVibeTag);
        }
    }
}
