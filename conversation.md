# Ollama 多模型管理与热切换

> **Workspace:** /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17

---

**User**

在现有的 OllamaManager 基础上，增加多模型管理功能：支持同时配置多个 Ollama 模型用于不同场景（diff 描述、密钥检测、代码审查），提供模型性能对比（响应时间、token 消耗），支持模型热切换。

**Assistant**

我来帮你在现有的 OllamaManager 基础上增加多模型管理功能。首先让我探索代码库，了解现有的实现结构。

### Relevant Code Snippets
1. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L1-L100
  — OllamaManager 类的定义，包含其主要方法和属性，用于与 Ollama 模型进行交互。
2. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L100-L200
  — 继续阅读 OllamaManager 类的其余部分，包括其方法实现，如加载模型和与模型交互。
3. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L200-L300
  — OllamaManager 类的最后部分，包括所有相关方法和构造函数的完整实现。
4. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L300-L400
  — 包含 OllamaManager 中的详细方法和变量定义，如与本地 Ollama 服务通信的实现。
5. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L400-L500
  — 读取 OllamaManager 类的其他方法和实现细节，包括如何处理模型的推理请求。
6. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L500-L600
  — 读取 OllamaManager 类中最后一个部分，包括配置和管理模型功能的代码。
7. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L600-L700
  — OllamaManager 类的后续实现部分，包含更多与模型通信相关的代码和配置。
8. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L700-L800
  — 读取 OllamaManager 的最后部分，包括有关模型管理和推理调用的实现细节。

To provide a complete analysis of the OllamaManager class, I will read the file in chunks and provide a summary of the class and its usage. I have already located the file and am now retrieving its content.


### Relevant Code Snippets
1. /home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java:L1-L360
  — OllamaManager 类的完整定义，包含其主要方法和属性，用于与 Ollama 模型进行交互。该类提供了检测 Ollama 运行状态、定位二进制文件、下载、启动服务以及模型管理等功能。

我看到项目中已经有了 `OllamaMultiModelManager`、`OllamaModelConfig` 和 `ModelPerfStats` 等相关类的引用。让我继续探索这些类的实现：


现在让我读取其他相关类的实现：


让我继续查找 `ModelScenario`、`ModelCallRecord` 和 `Settings` 类，以了解完整的实现：




让我继续探索代码，看看现有的 AI 调用代码和设置对话框：



现在让我查看实际使用多模型管理的服务类和设置对话框：




让我查看 `SettingsDialog` 和 `Context` 类，看看是否已有多模型配置的 UI 和初始化逻辑：





让我继续查看 `Settings` 类的剩余部分，确保有完整的 getter/setter 方法：




现在我已经全面了解了项目结构。看起来**大部分功能已经实现了**！让我验证代码是否可以正常编译，并检查是否有需要完善的地方：






发现了编译错误！让我修复这些问题。首先查看具体的错误行：






现在我来修复这些编译错误：








让我检查 `modelTable` 是否在构造函数中被正确初始化：







我看到 `modelTable` 声明为 `final` 但没有初始化。让我查看完整的 `buildAiModelsTab` 方法并修复：








我看到问题了。`modelTable` 声明为 `final` 但从未被初始化，方法中创建了局部变量 `table`。让我修复：










现在需要修复后面还在使用局部变量 `table` 的地方：












让我检查 `ModelTableModel` 类和 `refreshScenarioComboModels` 方法是否存在：











现在让我重新编译，看看是否还有其他错误：










编译成功了！现在让我分析一下现有实现。**好消息是大部分功能已经完整实现了**！让我增强 `OllamaManager`，添加一些辅助方法来更好地支持多模型管理：












现在让我增强 `OllamaManager`，添加对多模型管理有用的辅助方法：














现在让我在 `OllamaManager` 中添加多模型管理的辅助方法：


















现在让我再次编译验证：




















编译成功！现在让我增强 `OllamaModelPerfDialog`，添加场景绑定选择和模型热切换功能，让它不仅能显示性能对比，还能直接管理模型绑定：




















现在让我增强 `OllamaModelPerfDialog`，添加场景绑定面板和热切换功能：






















让我添加需要的 import 语句：
























现在让我编译验证：


























编译成功！现在让我运行诊断检查确保代码质量，并更新任务状态：


























诊断通过！让我做最后一次完整编译确认：




























完美！所有任务已完成，编译成功。让我总结一下完成的工作：

---

## 多模型管理功能实现总结

### 现有架构分析

项目中已经有了相当完整的多模型管理基础架构：

| 组件 | 位置 | 功能 |
|------|------|------|
| `OllamaMultiModelManager` | [OllamaMultiModelManager.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaMultiModelManager.java) | 核心多模型管理器，单例模式 |
| `OllamaModelConfig` | [OllamaModelConfig.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaModelConfig.java) | 模型配置类（id、名称、URL、超时、温度等） |
| `ModelScenario` | [ModelScenario.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/ModelScenario.java) | 场景枚举：`DIFF_DESCRIPTION`、`SECRET_DETECTION`、`CODE_REVIEW` |
| `ModelPerfStats` | [ModelPerfStats.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/ModelPerfStats.java) | 性能统计（调用次数、成功率、延迟、token消耗） |
| `ModelCallRecord` | [ModelCallRecord.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/ModelCallRecord.java) | 单次调用记录 |
| `SettingsDialog` | [SettingsDialog.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/dialog/SettingsDialog.java) | 已有 "AI Models" 配置标签页 |

### 本次完成的工作

#### 1. 修复编译错误

- **`OllamaMultiModelManager.java`**: 添加了缺失的 `import com.az.gitember.data.Settings;`
- **`SettingsDialog.java`**: 修复了 `final` 变量赋值问题，将 `modelTable` 和 `modelTableModel` 改为非 final，并统一使用字段而非局部变量

#### 2. 增强 `OllamaManager` - 多模型辅助方法

在 [OllamaManager.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/OllamaManager.java#L279-L457) 中新增了以下方法：

| 方法 | 功能 |
|------|------|
| `listLocalModels()` | 获取所有本地模型的详细信息（名称、大小、修改时间等） |
| `listLocalModels(String baseUrl)` | 支持指定服务器 URL |
| `listLocalModelNames()` | 仅获取模型名称列表 |
| `checkModelsAvailable(Collection)` | 批量检查多个模型的可用性 |
| `isModelAvailable(String, String)` | 指定服务器检查模型可用性 |
| `pingModel(String, String)` | 发送测试请求验证模型可加载和响应 |
| `getVersion()` / `getVersion(String)` | 获取 Ollama 服务器版本 |

#### 3. 增强 `OllamaModelPerfDialog` - 热切换支持

在 [OllamaModelPerfDialog.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/dialog/OllamaModelPerfDialog.java) 中增加了：

- **场景绑定面板**：为每个场景（Diff Description、Secret Detection、Code Review）提供下拉选择框
- **实时状态显示**：显示当前绑定模型的调用次数和平均延迟
- **"Apply Bindings" 按钮**：一键应用新的模型绑定，立即生效
- **"Configure Models..." 按钮**：快速跳转到设置对话框管理模型配置
- **热切换机制**：通过 `OllamaMultiModelManager.applyRegistry()` 实现，进行中的调用不受影响，新调用立即使用新模型

### 核心功能特性

✅ **多模型配置**：支持配置多个 Ollama 模型，每个模型有独立的参数（URL、超时、温度等）

✅ **场景绑定**：为三个场景分别绑定不同的模型
- `DIFF_DESCRIPTION` - 生成 diff 描述
- `SECRET_DETECTION` - 密钥检测
- `CODE_REVIEW` - 代码审查

✅ **性能统计**：
- 调用次数、成功率
- 平均延迟、P50/P95 延迟
- Token 消耗（每秒 token 数、平均 token 数）

✅ **模型热切换**：
- 更改绑定后立即生效
- 进行中的调用不受影响
- 模型实例缓存自动清理重建

✅ **配置持久化**：所有配置自动保存到用户 Settings

✅ **服务层集成**：三个 AI 服务已全部接入多模型管理
- [LlmDiffDescriptionService.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/LlmDiffDescriptionService.java)
- [LlmCodeReviewService.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/LlmCodeReviewService.java)
- [LlmSecretDetector.java](file:///home/jiangyong/ws/bytedance/solo0601/JY-073/JY-073-17/src/main/java/com/az/gitember/service/detector/impl/LlmSecretDetector.java)

### 验证结果

- ✅ Maven 编译成功
- ✅ GetDiagnostics 无错误
- ✅ 所有代码遵循现有代码风格和约定

---

