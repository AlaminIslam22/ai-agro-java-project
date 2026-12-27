# AgroAI v3.0 Website Integration

Model: v3_0_hier_unknown_rejection_rice_tomato_2026-12-24_v1

## Contract
- POST /predict multipart file=image
- GET /health
- Preprocessing: RGB, resize 224x224, float32 0-255, NO /255
- Gate first: gate_unknown_prob >= 0.04690677491779687 => rejected=true, disease=null
- Else crop Rice/Tomato first, disease within crop, top3+confidence returned
- Invalid/non-image => HTTP 400
- Always show disclaimer: AI-assisted leaf image screening only; not a definitive diagnosis. Confirm with a qualified agronomist/plant pathologist before treatment.

## Run
pip install -r requirements.txt
uvicorn app:app --host 0.0.0.0 --port 8000

## Metrics (final reporting only)
{
  "unknown_test": {
    "n": 753,
    "unknown_rejection_rate": 0.99867197875166,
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
        "rejection": 1.0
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
        "rejection": 1.0
      },
      "unsupported_jute": {
        "n": 115,
        "rejection": 0.991304347826087
      },
      "unsupported_mango": {
        "n": 170,
        "rejection": 1.0
      }
    },
    "nonleaf_n": 187,
    "nonleaf_rejection": 1.0,
    "blurry_distant_rejection": 1.0
  },
  "v29_unknown_test_resolved": {
    "n_resolved": 762,
    "n_v29_test_total": 1043,
    "unknown_rejection_rate": 0.9960629921259843,
    "per_category": {
      "fruit": {
        "n": 127,
        "rejection": 1.0
      },
      "unsupported_chilli_leaf": {
        "n": 250,
        "rejection": 0.996
      },
      "unsupported_jute": {
        "n": 135,
        "rejection": 0.9925925925925926
      },
      "unsupported_mango": {
        "n": 250,
        "rejection": 0.996
      }
    },
    "note": "SHA-resolved; excluded from v3 train/val/test; final only"
  },
  "tricrop_locked_tomato_reserve": {
    "n": 1454,
    "crop_acc": 1.0,
    "crop_mismatch_rate": 0.0,
    "gated_top1": 0.9154057771664375,
    "gated_top3": 1.0,
    "false_rejection_rate": 0.03370013755158184,
    "coverage": 0.9662998624484181,
    "accepted_top1": 0.9167259786476868,
    "per_class": {
      "Tomato__Healthy": {
        "n": 537,
        "acc": 0.9869646182495344,
        "false_rejection": 0.0148975791433892
      },
      "Tomato__Septoria_Leaf_Spot": {
        "n": 647,
        "acc": 0.8964451313755796,
        "false_rejection": 0.0633693972179289
      },
      "Tomato__Verticillium_Wilt": {
        "n": 270,
        "acc": 0.8185185185185185,
        "false_rejection": 0.0
      }
    },
    "calibration_joint": [
      {
        "bin": 0.0,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.1,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.2,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.3,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.4,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.5,
        "n": 54,
        "acc": 0.5
      },
      {
        "bin": 0.6,
        "n": 67,
        "acc": 0.6417910447761194
      },
      {
        "bin": 0.7,
        "n": 78,
        "acc": 0.6794871794871795
      },
      {
        "bin": 0.8,
        "n": 96,
        "acc": 0.78125
      },
      {
        "bin": 0.9,
        "n": 1159,
        "acc": 0.9775668679896462
      }
    ]
  },
  "copallin_rice_test": {
    "n": 790,
    "crop_acc": 1.0,
    "crop_mismatch_rate": 0.0,
    "gated_top1": 0.9544303797468354,
    "gated_top3": 1.0,
    "false_rejection_rate": 0.006329113924050633,
    "coverage": 0.9936708860759493,
    "accepted_top1": 0.9554140127388535,
    "per_class": {
      "Rice__Brown_Spot": {
        "n": 290,
        "acc": 0.8896551724137931,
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
        "false_rejection": 0.016722408026755852
      }
    },
    "calibration_joint": [
      {
        "bin": 0.0,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.1,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.2,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.3,
        "n": 0,
        "acc": null
      },
      {
        "bin": 0.4,
        "n": 1,
        "acc": 0.0
      },
      {
        "bin": 0.5,
        "n": 16,
        "acc": 0.6875
      },
      {
        "bin": 0.6,
        "n": 16,
        "acc": 0.3125
      },
      {
        "bin": 0.7,
        "n": 26,
        "acc": 0.8076923076923077
      },
      {
        "bin": 0.8,
        "n": 32,
        "acc": 0.8125
      },
      {
        "bin": 0.9,
        "n": 699,
        "acc": 0.9885550786838341
      }
    ]
  }
}

production_ready=false; website_usable=true with rejection+disclaimer.
