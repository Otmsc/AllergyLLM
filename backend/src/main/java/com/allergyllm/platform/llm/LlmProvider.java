package com.allergyllm.platform.llm;

import java.util.List;

/**
 * 大模型调用统一接口。更换模型（DeepSeek / OpenAI / 本地服务）只需替换实现类，
 * 业务层不感知具体厂商。
 */
public interface LlmProvider {

    /** 提供方标识，如 DEEPSEEK / OPENAI。 */
    String name();

    String model();

    /** API Key 是否已配置（未配置时不发起网络调用）。 */
    boolean available();

    /**
     * 非流式对话。失败抛出 LlmException（TIMEOUT / UNAUTHORIZED / HTTP_xxx / NETWORK）。
     */
    LlmReply chat(List<LlmTurn> messages);

    /**
     * 流式对话。增量文本通过 sink.onDelta 回调，结束或中断时回调 sink.onFinish/onError。
     * 不做重试：流式重试会导致内容重复输出。
     * 返回 StreamHandle，调用方可随时 close() 中断；方法本身不阻塞。
     */
    StreamHandle stream(List<LlmTurn> messages, StreamSink sink);

    interface StreamSink {

        void onDelta(String text);

        /** DEC-108：模型思考过程（reasoning_content）；不支持的模型不会回调。 */
        default void onReasoning(String text) {
        }

        void onFinish(String finishReason);

        void onError(LlmException exception);

        /** 流式 usage chunk 回调（DEC-069）；不支持的提供方可不回调。 */
        default void onUsage(LlmUsage usage) {
        }
    }
}
