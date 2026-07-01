package com.hallo.fw.io;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWLogUtil;


/**
 * @author zhangxiaofeng@hyron.com
 * @date 2023/07/06
 */
public class FWFile {
	public static void move(String from, String to) {
		File file = new File(from);
		File atFile = new File(to);

		File fileParent = atFile.getParentFile();
		// 判断是否存在
		if (!fileParent.exists()) {
			// 创建父目录文件
			fileParent.mkdirs();
		}

		file.renameTo(atFile);
	}

	/**
	 * 随机文件名取得
	 * 
	 * @return
	 */
	public static String getTempFileName() {
		return getTempFileName(null);
	}

	public static String getTempFileName(String suffix) {
		String tempName = UUID.randomUUID().toString();
		if (suffix != null) {
			tempName += suffix;
		}
		return tempName;
	}

	/**
	 * 指定路径下的随机文件全路径取得
	 * 
	 * @param basePath
	 * @return
	 */
	public static String getTempFilePath(String basePath) {
		String tempFileName = getTempFileName(null);
		return Paths.get(basePath, tempFileName).toString();
	}

	public static boolean delete(String path) {
		File file = new File(path);
		return file.delete();
	}

	public static byte[] readBytes(InputStream is) {

		try (BufferedInputStream in = new BufferedInputStream(is);
				ByteArrayOutputStream bos = new ByteArrayOutputStream();) {

			int buf_size = 1024;
			byte[] buffer = new byte[buf_size];
			int len = 0;
			while (-1 != (len = in.read(buffer, 0, buf_size))) {
				bos.write(buffer, 0, len);
			}
			return bos.toByteArray();
		} catch (IOException e) {
			FWLogUtil.error(e);
		}

		return null;
	}

	public static byte[] readBytes(String filePath) {
		File f = new File(filePath);

		try (FileInputStream in = new FileInputStream(f);) {
			return readBytes(in);
		} catch (IOException e) {
			FWLogUtil.error(e);
		}

		return null;
	}

	public static String readText(String filePath) {
		File file = new File(filePath);

		FileInputStream fileInputStream = null;
		try {
			byte[] buffer = new byte[(int) file.length()];
			fileInputStream = new FileInputStream(file);
			fileInputStream.read(buffer);

			return new String(buffer, "utf-8");
		} catch (IOException e) {
			e.printStackTrace();
		} finally {
			if (fileInputStream != null) {
				try {
					fileInputStream.close();
				} catch (IOException e) {
					e.printStackTrace();
				}
			}
		}

		return null;
	}

	public static void writeText(String filePath, String text) {
		BufferedWriter bwt = null;
		try {
			bwt = new BufferedWriter(new PrintWriter(filePath, "utf-8"));
			bwt.write(text);
		} catch (IOException e) {
			e.printStackTrace();
		} finally {
			if (bwt != null) {
				try {
					bwt.close();
				} catch (IOException e) {
					e.printStackTrace();
				}
			}
		}
	}

	public static boolean existsDir(String folder) {
		File file = new File(folder);
		if (file.exists()) {
			if (file.isDirectory()) {
				return true;
			}
		}
		return false;
	}

	public static boolean existsFile(String path) {
		File file = new File(path);
		if (file.exists()) {
			if (file.isFile()) {
				return true;
			}
		}
		return false;
	}

	public static boolean makeDir(String path) {
		File file = new File(path);

		if (file.exists()) {
			if (!file.isDirectory()) {
				// 存在但不是文件夹
				return false;
			}
			return true;
		}

		file.mkdirs();
		return true;
	}

	/**
	 * 将文件写入流
	 * 
	 * @param filePath
	 * @param os
	 * @return
	 */
	public static boolean write(String filePath, OutputStream os) {
		try (InputStream is = new BufferedInputStream(new FileInputStream(filePath))) {

			int len;
			byte[] buffer = new byte[1024 * 1024];

			while ((len = is.read(buffer)) > 0) {
				os.write(buffer, 0, len);
			}
		} catch (Exception e) {
			FWLogUtil.error(e);
			return false;
		}

		return true;
	}

	// 写入内容文件并保存
	public static void save(String path, byte[] content) {
		File file = new File(path);
		if (file.exists()) {
			// 如果存在先删除
			file.delete();
		}

		File fileParent = file.getParentFile();
		// 判断是否存在
		if (!fileParent.exists()) {
			// 创建父目录文件
			fileParent.mkdirs();
		}

		try (FileOutputStream fos = new FileOutputStream(path)) {
			fos.write(content);
		} catch (IOException e) {
			throw new BizException("保存文件错误。");
		}
	}

	public static boolean copyFile(String sourceFilePath, String targetFilePath) {
		File sourceFile = new File(sourceFilePath);
		File targetFile = new File(targetFilePath);

		if (!existsFile(sourceFilePath)) {
			return false;
		}

		if (!existsFile(targetFilePath)) {
			makeDir(targetFile.getParent());
		} else {
			targetFile.delete();
		}

		try {
			Files.copy(sourceFile.toPath(), targetFile.toPath());
			return true;
		} catch (IOException e) {
			e.printStackTrace();
			return false;
		}
	}

	public static boolean write(String filePath, byte[] buffer) {
		if (buffer == null) {
			return false;
		}

		try (OutputStream os = new BufferedOutputStream(new FileOutputStream(filePath))) {
			os.write(buffer, 0, buffer.length);
		} catch (Exception e) {
			FWLogUtil.error(e);
			return false;
		}

		return true;
	}
}
