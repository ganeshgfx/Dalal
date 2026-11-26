package ganesh.gfx.dalal.shizuku;

import ganesh.gfx.dalal.shizuku.OperationResult;

interface IPackageManagerService {
    OperationResult enablePackage(String packageName, int userId);
    OperationResult disablePackage(String packageName, int userId);
    boolean isPackageEnabled(String packageName, int userId);
    void destroy();
}
