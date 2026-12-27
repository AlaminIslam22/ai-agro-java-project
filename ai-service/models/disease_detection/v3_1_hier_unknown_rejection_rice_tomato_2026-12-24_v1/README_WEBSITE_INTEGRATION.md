# AgroAI v3.1 Website Integration

Model: v3_1_hier_unknown_rejection_rice_tomato_2026-12-24_v1
POST /predict multipart file; GET /health. RGB 224x224 float32 0-255 NO /255. Gate threshold 0.26049057063460507: gate_unknown_prob>=threshold => rejected=true disease=null. Else crop Rice/Tomato, disease within crop, top3+confidence+disclaimer. Invalid image HTTP 400.

Run: pip install -r requirements.txt; uvicorn app:app --host 0.0.0.0 --port 8000

Metrics final only:
{
  "unknown_test": {
    "n": 753,
    "unknown_rejection_rate": 0.99734395750332,
    "per_category": {
      "fruit": {
        "n": 111,
        "rejection": 1.0
      },
      "nonleaf_animal": {
        "n": 32,
        "rejection": 1.0
      },
      "nonleaf_food": {
        "n": 8,
        "rejection": 1.0
      },
      "nonleaf_object_building": {
        "n": 63,
        "rejection": 0.9841269841269841
      },
      "nonleaf_other": {
        "n": 15,
        "rejection": 1.0
      },
      "nonleaf_person_hand": {
        "n": 35,
        "rejection": 1.0
      },
      "nonleaf_vehicle_road": {
        "n": 31,
        "rejection": 1.0
      },
      "nonleaf_weed_other_leaf": {
        "n": 3,
        "rejection": 1.0
      },
      "unsupported_chilli_leaf": {
        "n": 170,
        "rejection": 0.9941176470588236
      },
      "unsupported_jute": {
        "n": 115,
        "rejection": 1.0
      },
      "unsupported_mango": {
        "n": 170,
        "rejection": 1.0
      }
    },
    "nonleaf_n": 187,
    "nonleaf_rejection": 0.9946524064171123,
    "blurry_distant_rejection": 0.9920318725099602
  },
  "v29_unknown_test_resolved": {
    "n_resolved": 762,
    "n_total": 1043,
    "unknown_rejection_rate": 0.994750656167979
  },
  "tricrop_locked_tomato_reserve": {
    "n": 1454,
    "crop_acc": 1.0,
    "crop_mismatch_rate": 0.0,
    "gated_top1": 0.9442916093535075,
    "gated_top3": 1.0,
    "false_rejection_rate": 0.013067400275103164,
    "coverage": 0.9869325997248969,
    "accepted_top1": 0.9435540069686411,
    "per_class": {
      "Tomato__Healthy": {
        "n": 537,
        "acc": 0.9962756052141527,
        "false_rejection": 0.0111731843575419
      },
      "Tomato__Septoria_Leaf_Spot": {
        "n": 647,
        "acc": 0.9072642967542504,
        "false_rejection": 0.02009273570324575
      },
      "Tomato__Verticillium_Wilt": {
        "n": 270,
        "acc": 0.9296296296296296,
        "false_rejection": 0.0
      }
    }
  },
  "copallin_rice_test": {
    "n": 790,
    "crop_acc": 1.0,
    "crop_mismatch_rate": 0.0,
    "gated_top1": 0.9721518987341772,
    "gated_top3": 1.0,
    "false_rejection_rate": 0.0012658227848101266,
    "coverage": 0.9987341772151899,
    "accepted_top1": 0.973384030418251,
    "per_class": {
      "Rice__Brown_Spot": {
        "n": 290,
        "acc": 0.9379310344827586,
        "false_rejection": 0.0
      },
      "Rice__Healthy": {
        "n": 201,
        "acc": 1.0,
        "false_rejection": 0.0
      },
      "Rice__Rice_Blast": {
        "n": 299,
        "acc": 0.9866220735785953,
        "false_rejection": 0.0033444816053511705
      }
    }
  }
}
