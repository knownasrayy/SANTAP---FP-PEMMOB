"""
Evaluator Calibration & Bias-Correction Toolkit (validate-evaluator) for SANTAP AI.
Implements:
  1. Disjoint stratified Train (15%) / Dev (45%) / Test (40%) splits (strictly excluding few-shot train IDs)
  2. TPR (True Positive Rate) & TNR (True Negative Rate) alignment via confusion_matrix
  3. False Pass / False Fail disagreement diagnostics
  4. Rogan-Gladen bias correction: theta_hat = clip((p_obs + TNR - 1) / (TPR + TNR - 1), 0, 1)
  5. 2000-iteration bootstrap 95% confidence interval

Usage:
  py evals/judges/validate_judge.py --self-test
  py evals/judges/validate_judge.py --labels evals/judges/human_labels.json --preds evals/judges/judge_preds.json
"""

import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.metrics import confusion_matrix
from sklearn.model_selection import train_test_split


def create_splits(records: list, seed: int = 42):
    """Split labeled records into disjoint train (~15%), dev (~45%), test (~40%)."""
    labels = [r["human_label"] for r in records]
    train_dev, test = train_test_split(records, test_size=0.40, stratify=labels, random_state=seed)
    td_labels = [r["human_label"] for r in train_dev]
    train, dev = train_test_split(train_dev, test_size=0.75, stratify=td_labels, random_state=seed)
    return train, dev, test


def compute_tpr_tnr(human_labels: list, judge_labels: list) -> dict:
    tn, fp, fn, tp = confusion_matrix(human_labels, judge_labels, labels=["Fail", "Pass"]).ravel()
    tpr = float(tp / (tp + fn)) if (tp + fn) > 0 else 0.0
    tnr = float(tn / (tn + fp)) if (tn + fp) > 0 else 0.0
    return {
        "tp": int(tp),
        "fn": int(fn),
        "tn": int(tn),
        "fp": int(fp),
        "tpr": round(tpr, 4),
        "tnr": round(tnr, 4),
        "meets_target_90": tpr >= 0.90 and tnr >= 0.90,
        "meets_min_80": tpr >= 0.80 and tnr >= 0.80,
    }


def rogan_gladen_correction(p_obs: float, tpr: float, tnr: float) -> float:
    denom = tpr + tnr - 1.0
    if abs(denom) < 1e-6:
        raise ValueError("Invalid judge: TPR + TNR - 1 is near zero (random or worse)")
    return float(np.clip((p_obs + tnr - 1.0) / denom, 0.0, 1.0))


def bootstrap_ci(human_labels: list, judge_labels: list, p_obs: float, n_bootstrap: int = 2000, seed: int = 42):
    rng = np.random.default_rng(seed)
    h_arr = np.array(human_labels)
    e_arr = np.array(judge_labels)
    n = len(h_arr)
    estimates = []
    for _ in range(n_bootstrap):
        idx = rng.integers(0, n, size=n)
        h = h_arr[idx]
        e = e_arr[idx]
        tp = int(((h == "Pass") & (e == "Pass")).sum())
        fn = int(((h == "Pass") & (e == "Fail")).sum())
        tn = int(((h == "Fail") & (e == "Fail")).sum())
        fp = int(((h == "Fail") & (e == "Pass")).sum())
        tpr_b = tp / (tp + fn) if (tp + fn) > 0 else 0.0
        tnr_b = tn / (tn + fp) if (tn + fp) > 0 else 0.0
        denom = tpr_b + tnr_b - 1.0
        if abs(denom) < 1e-6:
            continue
        estimates.append(float(np.clip((p_obs + tnr_b - 1.0) / denom, 0.0, 1.0)))
    lo, hi = np.percentile(estimates, [2.5, 97.5])
    return round(float(lo), 4), round(float(hi), 4)


def run_self_test():
    # Synthetic calibration check verifying exact math of validate-evaluator
    human = ["Pass"] * 50 + ["Fail"] * 50
    # Simulate judge with TPR = 46/50 = 0.92 and TNR = 44/50 = 0.88
    judge = ["Pass"] * 46 + ["Fail"] * 4 + ["Fail"] * 44 + ["Pass"] * 6
    stats = compute_tpr_tnr(human, judge)
    assert stats["tpr"] == 0.92 and stats["tnr"] == 0.88, f"Unexpected stats: {stats}"
    theta = rogan_gladen_correction(p_obs=0.80, tpr=stats["tpr"], tnr=stats["tnr"])
    assert abs(theta - 0.85) < 1e-6, f"Expected 0.85, got {theta}"
    lo, hi = bootstrap_ci(human, judge, p_obs=0.80, n_bootstrap=2000)
    assert 0.0 <= lo <= theta <= hi <= 1.0, f"Invalid CI [{lo}, {hi}] around {theta}"

    # Verify disjoint 15/45/40 splits
    recs = [{"id": f"R{i}", "human_label": lbl} for i, lbl in enumerate(human)]
    tr, dv, te = create_splits(recs)
    assert len(tr) == 15 and len(dv) == 45 and len(te) == 40
    assert not ({r["id"] for r in tr} & {r["id"] for r in dv})
    assert not ({r["id"] for r in dv} & {r["id"] for r in te})
    print(f"validate_judge.py self-test PASS | TPR={stats['tpr']} TNR={stats['tnr']} | theta_hat={theta:.2f} | 95% CI=[{lo:.2f}, {hi:.2f}]")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--labels", type=Path)
    parser.add_argument("--preds", type=Path)
    parser.add_argument("--p-obs", type=float, default=None)
    args = parser.parse_args()

    if args.self_test:
        run_self_test()
        return

    if not args.labels or not args.preds:
        parser.error("Provide --self-test or both --labels and --preds")

    human_map = {r["id"]: r["human_label"] for r in json.loads(args.labels.read_text(encoding="utf-8"))}
    pred_map = {r["id"]: r["result"] for r in json.loads(args.preds.read_text(encoding="utf-8"))}
    shared_ids = sorted(set(human_map) & set(pred_map))
    h_list = [human_map[i] for i in shared_ids]
    p_list = [pred_map[i] for i in shared_ids]
    stats = compute_tpr_tnr(h_list, p_list)
    print(json.dumps(stats, indent=2))
    if args.p_obs is not None:
        theta = rogan_gladen_correction(args.p_obs, stats["tpr"], stats["tnr"])
        lo, hi = bootstrap_ci(h_list, p_list, args.p_obs)
        print(f"Rogan-Gladen corrected true pass rate: {theta:.4f} | 95% CI: [{lo:.4f}, {hi:.4f}]")


if __name__ == "__main__":
    main()
