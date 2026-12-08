package com.santap.app.ui.favorite;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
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
import com.santap.app.ui.common.MoodInsightAnalyzer;
import com.santap.app.ui.common.SantapMotion;
import com.santap.app.ui.detail.PlaceDetailActivity;
import com.santap.app.ui.main.MainActivity;

import java.util.List;
import java.util.Locale;

public class FavoriteHistoryFragment extends Fragment {

    private SantapRepository repository;
    private RecyclerView rvFavHistory;
    private TextView tvEmptyState;
    private TextView tvInsightDominantMood;
    private TextView tvInsightTopCategory;
    private TextView tvInsightAvgScore;
    private TextView tvInsightSummary;
    private View barInsightWarm;
    private View barInsightCalm;
    private View barInsightFresh;
    private MaterialButton btnReplayLastSession;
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
        tvInsightDominantMood = view.findViewById(R.id.tvInsightDominantMood);
        tvInsightTopCategory = view.findViewById(R.id.tvInsightTopCategory);
        tvInsightAvgScore = view.findViewById(R.id.tvInsightAvgScore);
        tvInsightSummary = view.findViewById(R.id.tvInsightSummary);
        barInsightWarm = view.findViewById(R.id.barInsightWarm);
        barInsightCalm = view.findViewById(R.id.barInsightCalm);
        barInsightFresh = view.findViewById(R.id.barInsightFresh);
        btnReplayLastSession = view.findViewById(R.id.btnReplayLastSession);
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
        bindMoodInsightCard();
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

    private void bindMoodInsightCard() {
        if (repository == null || !isAdded()) {
            return;
        }
        MoodInsightAnalyzer.InsightSummary summary = MoodInsightAnalyzer.analyze(
                repository.getAiHistory(),
                repository.getFavoritePlaces(),
                repository.getPersonalTasteSummary()
        );
        if (tvInsightDominantMood != null) {
            String suffix = summary.dominantMoodCount > 0 ? " (" + summary.dominantMoodCount + "x)" : "";
            tvInsightDominantMood.setText(summary.dominantMood + suffix);
        }
        if (tvInsightTopCategory != null) {
            tvInsightTopCategory.setText(summary.topCategory);
        }
        if (tvInsightAvgScore != null) {
            tvInsightAvgScore.setText(String.format(Locale.ROOT, "✦ %d%%", summary.avgMatchScore));
        }
        if (tvInsightSummary != null) {
            tvInsightSummary.setText(summary.summaryText);
        }
        setBarWeight(barInsightWarm, summary.warmRatio);
        setBarWeight(barInsightCalm, summary.calmRatio);
        setBarWeight(barInsightFresh, summary.freshRatio);

        if (btnReplayLastSession != null) {
            boolean hasPlace = summary.lastSessionPlace != null && !summary.lastSessionPlace.isEmpty();
            String label = hasPlace
                    ? "↻ Ulangi Sesi Terakhir (" + summary.lastSessionMood + " • " + summary.lastSessionPlace + ")"
                    : "↻ Ulangi Sesi Terakhir (" + summary.lastSessionMood + ")";
            btnReplayLastSession.setText(label);
            btnReplayLastSession.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                SantapMotion.animateSelectionPop(btnReplayLastSession);
                repository.setPendingReplaySession(summary.lastSessionMood, summary.lastSessionPrompt);
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).switchToTab(R.id.nav_ai);
                }
            });
        }
    }

    private static void setBarWeight(@Nullable View bar, float ratio) {
        if (bar == null) return;
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) lp).weight = Math.max(0.08f, ratio);
            bar.setLayoutParams(lp);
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
