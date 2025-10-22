# Obsidian KB Search

Obsidian Knowledge Base Search with RAG (Retrieval Augmented Generation) powered by Ollama and ChromaDB.

## 概要

※学習目的でVibe Codingで雑に緩く作ったアプリです。  
Obsidian vaultに保存されたMarkdownファイルを検索し、RAG技術を使って質問に回答するシステムです。ベクトル検索により関連するチャンクを取得し、LLMが文脈を踏まえた回答を生成します。

## 主な機能

- **Markdownファイルのインデックス作成**: Obsidian vaultのMarkdownファイルを自動的にチャンク分割してベクトル化
- **セマンティック検索**: ベクトル類似度による高精度な検索
- **RAG回答生成**: 検索結果を基にLLMが文脈に沿った回答を生成
- **タグフィルタリング**: `#タグ` によるフィルタリング検索
- **差分インデックス**: 変更されたファイルのみを再インデックス
- **Webインターフェース**: ブラウザから簡単に検索・管理

## 技術スタック

- **Spring Boot 3.5.6** - アプリケーションフレームワーク
- **Java 21** - プログラミング言語
- **Ollama** - ローカルLLM実行環境
  - `llama3.2` - テキスト生成モデル
  - `mxbai-embed-large` - 埋め込みモデル
- **ChromaDB** - ベクトルデータベース
- **LangChain4j** - LLM統合フレームワーク
- **Flexmark** - Markdownパーサー
- **Docker & Docker Compose** - コンテナ化

## 前提条件

- Docker Desktop がインストールされていること
- WSL2 (Windows) または Linux/Mac環境
- 最低8GBのメモリ推奨（Ollamaモデルの実行に必要）

## セットアップ

### 1. リポジトリのクローン

```bash
git clone https://github.com/dev-hk/obsidian-kb-search.git
cd obsidian-kb-search
```

### 2. Obsidian Vaultのパス設定

環境変数でObsidian vaultのパスを設定します：

```bash
# Linux/Mac/WSL
export OBSIDIAN_VAULT_HOST_PATH=/path/to/your/obsidian/vault

# Windows (PowerShell)
$env:OBSIDIAN_VAULT_HOST_PATH="C:\Users\YourName\Documents\ObsidianVault"
```

または、`.env`ファイルをプロジェクトルートに作成：

```bash
OBSIDIAN_VAULT_HOST_PATH=/mnt/c/Users/YourName/Documents/ObsidianVault
```

**注意**: `docker-compose.yml`を直接編集してパスを指定することもできますが、GitHubにpushする際は個人パスが含まれないよう注意してください。

### 3. Docker Composeで起動

```bash
docker-compose up -d
```

初回起動時は以下の処理が自動的に実行されます：
- アプリケーションのビルド
- ChromaDBコンテナの起動
- Ollamaコンテナの起動とモデルのダウンロード（数分かかります）

### 4. Ollamaモデルのインストール確認

```bash
# llama3.2のインストール
docker exec obsidian-kb-search_ollama_1 ollama pull llama3.2

# mxbai-embed-largeのインストール
docker exec obsidian-kb-search_ollama_1 ollama pull mxbai-embed-large

# インストール済みモデルの確認
docker exec obsidian-kb-search_ollama_1 ollama list
```

## 使い方

### Web UI

ブラウザで http://localhost:8080/ にアクセス

#### インデックス作成

1. 「Index Management」タブを開く
2. 「Create Index」ボタンをクリック（初回）
3. 完了まで待つ（ファイル数に応じて数分かかる場合があります）

**重要**: 再インデックスする場合は必ず「Force Reindex」ボタンを使用してください。通常の「Create Index」を複数回実行すると、データが重複します。

#### 検索

1. 「Search」タブで検索クエリを入力
2. オプション設定：
   - **Top K**: 取得する関連チャンク数（デフォルト: 5）
   - **Score Threshold**: 類似度スコアの閾値
   - **Tags**: タグでフィルタリング（カンマ区切り、例: `#プログラミング,#Java`）
3. 「Search」ボタンをクリック
4. LLMが生成した回答と出典が表示されます

### REST API

#### インデックス作成

```bash
# 初回インデックス作成
curl -X POST http://localhost:8080/api/index \
  -H "Content-Type: application/json"

# 強制再インデックス（既存データをクリア）
curl -X POST http://localhost:8080/api/index \
  -H "Content-Type: application/json" \
  -d '{"forceReindex": true}'

# 差分インデックス（変更ファイルのみ）
curl -X PUT http://localhost:8080/api/index/incremental \
  -H "Content-Type: application/json"
```

#### 検索

```bash
# 基本的な検索
curl -X POST http://localhost:8080/api/search \
  -H "Content-Type: application/json" \
  -d '{"query": "Javaについて教えて"}'

# 詳細オプション付き検索
curl -X POST http://localhost:8080/api/search \
  -H "Content-Type: application/json" \
  -d '{
    "query": "プログラミング言語の選び方",
    "topK": 5,
    "scoreThreshold": 0.5,
    "tags": ["#プログラミング", "#Java"]
  }'
```

#### インデックスステータス確認

```bash
curl http://localhost:8080/api/index/status
```

## 設定

### application.properties

```properties
# Obsidian vault設定
obsidian.vault.path=${OBSIDIAN_VAULT_PATH:/vault}
obsidian.vault.paths=${OBSIDIAN_VAULT_PATHS:}

# Ollama設定
ollama.base-url=${OLLAMA_BASE_URL:http://ollama:11434}
ollama.chat-model=${OLLAMA_CHAT_MODEL:llama3.2}
ollama.embedding-model=${OLLAMA_EMBEDDING_MODEL:mxbai-embed-large}

# ChromaDB設定
chromadb.base-url=${CHROMADB_BASE_URL:http://chromadb:8000}
chromadb.collection-name=${CHROMADB_COLLECTION_NAME:obsidian-kb}

# チャンク設定
chunk.size=${CHUNK_SIZE:500}
chunk.overlap=${CHUNK_OVERLAP:100}
chunk.max-per-file=${CHUNK_MAX_PER_FILE:200}

# RAG設定
rag.context.max-chunks=${RAG_CONTEXT_MAX_CHUNKS:5}
rag.context.max-length=${RAG_CONTEXT_MAX_LENGTH:3000}
```

## トラブルシューティング

### 検索結果が重複している

既存のインデックスデータが残っている可能性があります。以下のいずれかの方法で解決してください：

**方法1: Force Reindexを使用**
```bash
curl -X POST http://localhost:8080/api/index \
  -H "Content-Type: application/json" \
  -d '{"forceReindex": true}'
```

**方法2: 完全クリーンアップ（最も確実）**
```bash
docker-compose down
docker-compose up -d
# その後、WebUIまたはAPIでインデックスを作成
```

### Ollamaモデルがダウンロードされていない

ボリュームを削除した場合やエラーが発生した場合は、モデルを再度pullしてください：

```bash
docker exec obsidian-kb-search_ollama_1 ollama pull llama3.2
docker exec obsidian-kb-search_ollama_1 ollama pull mxbai-embed-large
```

### メモリ不足エラー

Ollamaモデルの実行には多くのメモリが必要です：
- Docker Desktopのメモリ割り当てを8GB以上に増やしてください
- 大量のファイルをインデックスする場合は、`chunk.max-per-file`を調整してください

### ファイルが読み込まれない

- Obsidian vaultのパスが正しいか確認してください
- Docker volumeマウントが正しく設定されているか確認してください（docker-compose.yml）
- ファイルのエンコーディングがUTF-8であることを確認してください

## アーキテクチャ

```
┌─────────────┐
│   Browser   │
│  (Web UI)   │
└──────┬──────┘
       │ HTTP
       ↓
┌─────────────────────────────────────┐
│     Spring Boot Application         │
│  ┌──────────┐  ┌──────────────┐    │
│  │Controller│→ │  RagService  │    │
│  └──────────┘  └──────┬───────┘    │
│                       ↓             │
│  ┌────────────────────────────┐    │
│  │    EmbeddingService        │    │
│  │  (mxbai-embed-large)       │    │
│  └────────────┬───────────────┘    │
│               ↓                     │
│  ┌────────────────────────────┐    │
│  │  VectorDbRepository        │    │
│  │  (ChromaDB client)         │    │
│  └────────────┬───────────────┘    │
└───────────────┼─────────────────────┘
                │
    ┌───────────┴───────────┐
    ↓                       ↓
┌──────────┐          ┌──────────┐
│ ChromaDB │          │  Ollama  │
│ (Vector  │          │  (LLM)   │
│  Store)  │          │          │
└──────────┘          └──────────┘
```

## 開発

### ビルド

```bash
./gradlew build
```

### テスト

```bash
./gradlew test
```

### ローカル実行（IDE）

1. ChromaDBとOllamaを起動:
   ```bash
   docker-compose up chromadb ollama -d
   ```

2. IDEでアプリケーションを実行

3. http://localhost:8080 にアクセス

## ライセンス

このプロジェクトは個人利用を目的としています。

## 参考資料

- [Ollama Documentation](https://github.com/ollama/ollama)
- [ChromaDB Documentation](https://docs.trychroma.com/)
- [LangChain4j Documentation](https://docs.langchain4j.dev/)
- [Flexmark Documentation](https://github.com/vsch/flexmark-java)
