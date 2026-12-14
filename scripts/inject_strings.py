import json

path = "src/app/src/main/assets/i18n/en.json"
with open(path, encoding="utf-8") as f:
    data = json.load(f)

data["strings"].update(
    {
        "agents.setupUi.autoSwitchModelOnLimit": "Auto-switch to a working model",
        "agents.setupUi.whenAModelsLimitIsUsed": "When a model's limit is used up or the model doesn't work, switch to the next model (the same provider's first) and ask again by itself.",
        "chat.viewModel.limitReachedSwitchedToModel": "Switched to {model}",
        "drawer.chatHistoryDrawer.anyAgentAndModelGiveIt": "Claude Code, any model. Give it a big job: it plans, runs teams of agents and keeps going",
    }
)

with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False, indent=2)

print("auto-switch strings injected")
