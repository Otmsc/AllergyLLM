# -*- coding: utf-8 -*-
"""扫描版 PDF OCR 提取脚本（DEC-047，供 app.rag.ocr.command 调用）。

用法：
    python scripts/ocr_pdf.py <pdf 路径>
stdout 输出 UTF-8 纯文本，与后端 PdfDocumentParser 的外部 OCR 约定一致：
    RAG_OCR_ENABLED=true
    RAG_OCR_COMMAND=python C:/path/to/scripts/ocr_pdf.py {file}

环境要求（本机 Python 3.15 暂无 paddlepaddle wheel，需另建 3.10-3.12 环境）：
    pip install paddlepaddle paddleocr
首次运行会自动下载 PP-OCR 模型。OCR 结果置信度有限，入库后必须人工逐字核对再审核。
"""
import sys


def extract(pdf_path: str) -> str:
    from paddleocr import PaddleOCR

    # PaddleOCR 3.x：predict 接口，关闭方向分类以加速纯文本文档
    try:
        engine = PaddleOCR(
            use_doc_orientation_classify=False,
            use_doc_unwarping=False,
            use_textline_orientation=False,
        )
        pages = []
        for result in engine.predict(pdf_path):
            texts = result.get("rec_texts") if isinstance(result, dict) else None
            if texts is None and hasattr(result, "json"):
                texts = result.json.get("res", {}).get("rec_texts")
            if texts:
                pages.append("\n".join(texts))
        if pages:
            return "\n\n".join(pages)
    except TypeError:
        pass

    # PaddleOCR 2.x 兜底：ocr(cls=True) 返回 [页][行] 结构
    engine = PaddleOCR(use_angle_cls=True, lang="ch", show_log=False)
    pages = []
    for page in engine.ocr(pdf_path, cls=True):
        lines = [line[1][0] for line in page if line and len(line) > 1]
        pages.append("\n".join(lines))
    return "\n\n".join(pages)


def main() -> int:
    if len(sys.argv) != 2:
        sys.stderr.write("usage: python ocr_pdf.py <pdf-path>\n")
        return 2
    sys.stdout.reconfigure(encoding="utf-8")
    text = extract(sys.argv[1])
    sys.stdout.write(text)
    return 0 if text.strip() else 1


if __name__ == "__main__":
    raise SystemExit(main())
