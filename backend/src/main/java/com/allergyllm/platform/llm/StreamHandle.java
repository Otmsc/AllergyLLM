package com.allergyllm.platform.llm;

import java.io.InputStream;

/**
 * 流式请求句柄：调用方可通过 close() 主动中断流式响应（用户取消/连接断开）。
 */
public final class StreamHandle implements AutoCloseable {

    private static final StreamHandle NONE = new StreamHandle(null);

    private final InputStream inputStream;

    public StreamHandle(InputStream inputStream) {
        this.inputStream = inputStream;
    }

    public static StreamHandle none() {
        return NONE;
    }

    public boolean active() {
        return inputStream != null;
    }

    public InputStream inputStream() {
        return inputStream;
    }

    @Override
    public void close() {
        if (inputStream == null) {
            return;
        }
        try {
            inputStream.close();
        } catch (Exception ignored) {
            // 关闭中断读取线程，异常无需处理
        }
    }
}
