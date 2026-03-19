import sys
import cv2
import numpy as np
from PIL import Image
import os
from math import sqrt


def main():
    img = cv2.imread("test1.png")
    if img is None:
        print("错误：无法读取图片test1.png")
        return
    new_img1 = Rotation(img)
    cv2.imwrite("result1.png", new_img1)
    new_img2 = ZoomInAndOut(img, 0.6)
    cv2.imwrite("result2.png", new_img2)



def img_to_png(input_img_path):
    file_name, _ = os.path.splitext(input_img_path)
    output_png_path = f"{file_name}_converted.png"

    try:
        with Image.open(input_img_path) as img:
            img.save(output_png_path, format="PNG")
        print(f"转换成功！PNG文件已保存至：{output_png_path}")
    except FileNotFoundError:
        print(f"错误：找不到文件「{input_img_path}」")
    except Exception as e:
        print(f"转换失败：{e}")



#放大或者缩小图像
def ZoomInAndOut(img, rate=1.0):
    height, width = img.shape[:2]
    new_height = int(np.round(height * rate))
    new_width = int(np.round(width * rate))
    new_img = np.zeros((new_height, new_width, 3), dtype=np.uint8)

    for y_new in range(new_height):
        for x_new in range(new_width):
            y_ori = y_new / rate
            x_ori = x_new / rate

            y0 = int(np.floor(y_ori))
            y1 = y0 + 1
            x0 = int(np.floor(x_ori))
            x1 = x0 + 1

            y0 = np.clip(y0, 0, height - 1)
            y1 = np.clip(y1, 0, height - 1)
            x0 = np.clip(x0, 0, width - 1)
            x1 = np.clip(x1, 0, width - 1)

            dy = y_ori - y0
            dx = x_ori - x0

            pixel = (1 - dx) * (1 - dy) * img[y0, x0] + \
                    dx * (1 - dy) * img[y0, x1] + \
                    (1 - dx) * dy * img[y1, x0] + \
                    dx * dy * img[y1, x1]

            new_img[y_new, x_new] = np.clip(pixel, 0, 255).astype(np.uint8)

    return new_img


#旋转图像
def Rotation(img):
    height, width = img.shape[:2]
    new_img = np.zeros((height, width, 3), dtype=np.uint8)

    a = int(np.round(height / 2))
    b = int(np.round(width /2))
    for y_new in range(height):
        for x_new in range(width):
            y_or0 = y_new - a
            x_or0 = x_new - b
            y_or1 = y_or0 * sqrt(1 / 2) - x_or0 * sqrt(1 / 2)
            x_or1 = x_or0 * sqrt(1 / 2) + y_or0 * sqrt(1 / 2)

            y_ori = y_or1 + a
            x_ori = x_or1 + b

            y0 = int(np.floor(y_ori))
            y1 = y0 + 1
            x0 = int(np.floor(x_ori))
            x1 = x0 + 1

            y0 = np.clip(y0, 0, height - 1)
            y1 = np.clip(y1, 0, height - 1)
            x0 = np.clip(x0, 0, width - 1)
            x1 = np.clip(x1, 0, width - 1)

            dy = y_ori - y0
            dx = x_ori - x0

            pixel = (1 - dx) * (1 - dy) * img[y0, x0] + \
                    dx * (1 - dy) * img[y0, x1] + \
                    (1 - dx) * dy * img[y1, x0] + \
                    dx * dy * img[y1, x1]

            new_img[y_new, x_new] = np.clip(pixel, 0, 255).astype(np.uint8)

    return new_img



if __name__ == "__main__":
    main()