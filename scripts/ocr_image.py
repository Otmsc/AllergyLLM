# -*- coding: utf-8 -*-
"""药品包装图片 OCR 提取脚本（DEC-104，供 app.drug-recognize.ocr-command 调用）。

用法：
    python scripts/ocr_image.py <图片路径>

stdout 输出 UTF-8 纯文本（逐行文本，按检测框从上到下、从左到右排序），与后端
DrugRecognizeService.runExternalOcr 的约定一致：
    DRUG_OCR_ENABLED=true
    DRUG_OCR_COMMAND=python C:/path/to/scripts/ocr_image.py {file}

环境要求（与 scripts/ocr_pdf.py 相同，需 Python 3.10–3.12 环境）：
    pip install paddlepaddle paddleocr
首次运行会自动下载 PP-OCR 模型。OCR 结果置信度有限，识别后的候选药品必须由用户确认。
"""
import sys


def extract(image_path: str) -> str:
    from paddleocr import PaddleOCR

    try:
        engine = PaddleOCR(
            use_doc_orientation_classify=False,
            use_doc_unwarping=False,
            use_textline_orientation=False,
        )
    except TypeError:
        # PaddleOCR 2.x 兼容
        engine = PaddleOCR(use_angle_cls=False, lang="ch", show_log=False)

    lines = []
    result = engine.ocr(image_path, cls=False) if hasattr(engine, "ocr") else engine.predict(image_path)
    for item in result or []:
        if item is None:
            continue
        # PaddleOCR 2.x: [ [box, (text, score)], ... ]
        if isinstance(item, list):
            for box_line in item:
                try:
                    text = box_line[1][0] if isinstance(box_line[1], (tuple, list)) else box_line[1]
                except Exception:
                    text = str(box_line)
                if text and str(text).strip():
                    lines.append(str(text).strip())
        elif isinstance(item, dict):
            for text in item.get("rec_texts") or []:
                if text and str(text).strip():
                    lines.append(str(text).strip())
    return "\n".join(lines)


def main() -> int:
    if len(sys.argv) < 2:
        sys.stderr.write("用法: python scripts/ocr_image.py <图片路径>\n")
        return 2
    try:
        text = extract(sys.argv[1])
    except Exception as exc:  # 失败时显式非 0 退出，由后端记录失败原因
        sys.stderr.write(f"OCR 失败: {exc}\n")
        return 1
    sys.stdout.write(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
