package com.santap.app.ui.favorite;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.tabs.TabLayout;
import com.santap.app.R;
import com.santap.app.data.SantapRepository;
import com.santap.app.data.model.Place;
import com.santap.app.ui.detail.PlaceDetailActivity;

import java.util.List;

public class FavoriteHistoryFragment extends Fragment {

    private SantapRepository repository;
    private RecyclerView rvFavHistory;
    private TextView tvEmptyState;
    private int currentTab = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_favorite_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = SantapRepository.getInstance();
        repository.ensureAssetsSeedLoaded(requireContext());

        TabLayout tabLayout = view.findViewById(R.id.tabLayout);
        rvFavHistory = view.findViewById(R.id.rvFavHistory);
        tvEmptyState = view.findViewById(R.id.tvEmptyState);
        rvFavHistory.setLayoutManager(new LinearLayoutManager(requireContext()));

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                refreshList();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) { }

            @Override
            public void onTabReselected(TabLayout.Tab tab) { }
        });

        refreshList();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshList();
    }

    private void refreshList() {
        if (currentTab == 0) {
            List<Place> favs = repository.getFavoritePlaces();
            if (favs.isEmpty()) {
                rvFavHistory.setVisibility(View.GONE);
                tvEmptyState.setVisibility(View.VISIBLE);
                tvEmptyState.setText("Belum ada tempat makan favorit.\nSimpan tempat favoritmu dari detail restoran!");
            } else {
                rvFavHistory.setVisibility(View.VISIBLE);
                tvEmptyState.setVisibility(View.GONE);
                rvFavHistory.setAdapter(new FavoritePlaceAdapter(favs, new FavoritePlaceAdapter.OnFavoriteActionListener() {
                    @Override
                    public void onRemoveFavorite(Place place) {
                        repository.setPlaceFavorite(place, false);
                        refreshList();
                    }

                    @Override
                    public void onEditVibeTags(Place place) {
                        showVibeTagDialog(place);
                    }

                    @Override
                    public void onOpenDetail(Place place) {
                        Intent intent = new Intent(requireContext(), PlaceDetailActivity.class);
                        intent.putExtra(PlaceDetailActivity.EXTRA_PLACE_ID, place.getId());
                        startActivity(intent);
                    }
                }));
            }
        } else {
            if (repository.getAiHistory().isEmpty()) {
                rvFavHistory.setVisibility(View.GONE);
                tvEmptyState.setVisibility(View.VISIBLE);
                tvEmptyState.setText("Belum ada riwayat rekomendasi AI.");
            } else {
                rvFavHistory.setVisibility(View.VISIBLE);
                tvEmptyState.setVisibility(View.GONE);
                rvFavHistory.setAdapter(new AiHistoryAdapter(repository.getAiHistory()));
            }
        }
    }

    private void showVibeTagDialog(Place place) {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_vibe_tags, null);
        ChipGroup cgTags = dialogView.findViewById(R.id.cgDialogVibeTags);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancelVibe);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSaveVibe);

        for (int i = 0; i < cgTags.getChildCount(); i++) {
            Chip chip = (Chip) cgTags.getChildAt(i);
            if (place.getVibeTags().contains(chip.getText().toString())) {
                chip.setChecked(true);
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setView(dialogView)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnSave.setOnClickListener(v -> {
            List<String> updatedTags = new java.util.ArrayList<>();
            for (int i = 0; i < cgTags.getChildCount(); i++) {
                Chip chip = (Chip) cgTags.getChildAt(i);
                if (chip.isChecked()) {
                    updatedTags.add(chip.getText().toString());
                }
            }
            repository.updatePlaceVibeTags(place, updatedTags);
            refreshList();
            dialog.dismiss();
        });
        dialog.show();
    }
}
