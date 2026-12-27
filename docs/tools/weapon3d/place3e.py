import cv2,numpy as np
def edge(v,s): g=[cv2.GaussianBlur(v[...,i].astype(np.float32),(0,0),s) for i in range(3)]; return np.sqrt(sum(cv2.Sobel(x,5,1,0)**2+cv2.Sobel(x,5,0,1)**2 for x in g))
