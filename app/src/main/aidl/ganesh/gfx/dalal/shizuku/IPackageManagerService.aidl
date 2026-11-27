package ganesh.gfx.dalal.shizuku;

import ganesh.gfx.dalal.shizuku.OperationResult;

interface IPackageManagerService {
    OperationResult enablePackage(String packageName, int userId);
    OperationResult disablePackage(String packageName, int userId);
    boolean isPackageEnabled(String packageName, int userId);
    String readTextFile(String path);
    boolean writeTextFile(String path, String content);
    void destroy();
}
