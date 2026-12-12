import json

path = "src/app/src/main/assets/i18n/en.json"
with open(path, encoding="utf-8") as f:
    data = json.load(f)

data["strings"].update(
    {
        "agents.setupUi.autoSwitchModelOnLimit": "Auto-switch model when its limit runs out",
        "agents.setupUi.whenAModelsLimitIsUsed": "When a model's limit is used up, switch to the next model (the same provider's first) and ask again by itself.",
        "chat.viewModel.limitReachedSwitchedToModel": "Limit reached — switched to {model}",
    }
)

with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)

print("auto-switch strings injected")
