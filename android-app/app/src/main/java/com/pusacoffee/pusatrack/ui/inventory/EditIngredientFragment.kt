package com.pusacoffee.pusatrack.ui.inventory

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentIngredientFormBinding
import com.pusacoffee.pusatrack.utils.ImageLoader
import com.pusacoffee.pusatrack.utils.IntentHelper
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.launch

class EditIngredientFragment : Fragment() {

    private var _binding: FragmentIngredientFormBinding? = null
    private val binding get() = _binding!!

    private var ingredient: Ingredient? = null
    private var selectedProcurement: ProcurementType = ProcurementType.SUPPLIED
    private var selectedPhotoPath: String? = null
    private var photoModified: Boolean = false
    private var pendingCameraFile: File? = null
    private var isSubmitting = false

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            selectedPhotoPath = file.absolutePath
            photoModified = true
            updatePhotoPreview()
        }
    }

    private val pickGalleryLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val savedPath = IntentHelper.copyImageUriToInternalStorage(requireContext(), uri)
            if (savedPath != null) {
                selectedPhotoPath = savedPath
                photoModified = true
                updatePhotoPreview()
            } else {
                Toast.makeText(requireContext(), "Gagal memuat foto dari galeri.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisYTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIngredientFormBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ingredientId = arguments?.getInt("ingredientId", -1) ?: -1
        ingredient = InventoryRepository.getIngredientById(ingredientId)
        val item = ingredient
        if (item == null) {
            findNavController().navigateUp()
            return
        }

        binding.tvScreenTitle.text = "Edit Bahan"
        binding.btnSubmit.text = "Simpan Perubahan"
        binding.layoutLockedStock.isVisible = true
        binding.layoutOpeningStock.isVisible = false
        binding.bannerOpeningStockInfo.isVisible = false

        binding.tvLockedStockValue.text =
            "${item.formatCurrentStockUsage()} (${item.formatPackageBreakdown()})"

        binding.etName.setText(item.ingredientName)
        binding.etPurchaseUnit.setText(item.purchaseUnit)
        binding.etUsageUnit.setText(item.usageUnit)
        binding.etPackageSize.setText(item.packageSize.toString())
        binding.etPackagePrice.setText(item.packagePrice.toString())
        binding.etMinPackages.setText(item.minimumStockPackages.toString())
        selectedProcurement = item.procurementType
        selectedPhotoPath = item.imagePath

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnTakePhoto.setOnClickListener {
            val (file, uri) = IntentHelper.createCameraPhotoTarget(requireContext())
            pendingCameraFile = file
            takePictureLauncher.launch(uri)
        }
        binding.btnPickGallery.setOnClickListener {
            pickGalleryLauncher.launch("image/*")
        }
        binding.btnRemovePhoto.setOnClickListener {
            selectedPhotoPath = null
            photoModified = true
            updatePhotoPreview()
        }

        binding.btnProcurementSupplied.setOnClickListener {
            it.performLightHaptic()
            selectedProcurement = ProcurementType.SUPPLIED
            updateProcurementUi()
        }
        binding.btnProcurementDirect.setOnClickListener {
            it.performLightHaptic()
            selectedProcurement = ProcurementType.DIRECT
            updateProcurementUi()
        }

        val watcher = {
            binding.layoutErrorBanner.isVisible = false
            updateLivePreviews()
        }
        binding.etUsageUnit.doAfterTextChanged { watcher() }
        binding.etPackageSize.doAfterTextChanged { watcher() }
        binding.etPackagePrice.doAfterTextChanged { watcher() }
        binding.etMinPackages.doAfterTextChanged { watcher() }

        binding.btnSubmit.setOnSafeClickListener {
            it.performLightHaptic()
            hideKeyboard()
            submitForm()
        }

        updatePhotoPreview()
        updateProcurementUi()
        updateLivePreviews()
    }

    private fun updatePhotoPreview() {
        val statusStrokeRes = when (ingredient?.stockStatus) {
            StockStatus.LOW -> R.color.accent_honey_stroke
            StockStatus.OUT -> R.color.accent_rose_stroke
            else -> R.color.accent_latte_stroke
        }
        binding.ivPhotoPreview.strokeColor = ColorStateList.valueOf(
            ContextCompat.getColor(requireContext(), statusStrokeRes)
        )
        val hasPhoto = ImageLoader.loadPhoto(
            imageView = binding.ivPhotoPreview,
            rawPath = selectedPhotoPath,
            fallbackView = binding.ivPhotoPlaceholder,
            enableCrossfade = true
        )
        binding.btnRemovePhoto.isVisible = hasPhoto
    }

    private fun updateProcurementUi() {
        val ctx = requireContext()
        val suppliedActive = selectedProcurement == ProcurementType.SUPPLIED
        binding.btnProcurementSupplied.setBackgroundResource(
            if (suppliedActive) R.drawable.bg_chip_selected else 0
        )
        binding.btnProcurementSupplied.setTextColor(
            ContextCompat.getColor(ctx, if (suppliedActive) R.color.bg_white else R.color.text_muted)
        )
        binding.btnProcurementDirect.setBackgroundResource(
            if (!suppliedActive) R.drawable.bg_chip_selected else 0
        )
        binding.btnProcurementDirect.setTextColor(
            ContextCompat.getColor(ctx, if (!suppliedActive) R.color.bg_white else R.color.text_muted)
        )
    }

    private fun updateLivePreviews() {
        val item = ingredient ?: return
        val unit = binding.etUsageUnit.text?.toString()?.trim().orEmpty().ifEmpty { item.usageUnit }
        val pkgSize = binding.etPackageSize.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val pkgPrice = binding.etPackagePrice.text?.toString()?.trim()?.toLongOrNull() ?: 0L
        val minPkg = binding.etMinPackages.text?.toString()?.trim()?.toIntOrNull() ?: 0

        val minUsage = minPkg * pkgSize
        binding.tvMinConversion.text = "= ${Ingredient.formatNumber(minUsage)} $unit"

        binding.tvPreviewPrimary.text =
            "Stok tetap: ${Ingredient.formatNumber(item.currentStock)} $unit"

        val unitCost = if (pkgSize > 0) {
            BigDecimal.valueOf(pkgPrice).divide(
                BigDecimal.valueOf(pkgSize.toLong()),
                8,
                RoundingMode.HALF_UP
            )
        } else {
            BigDecimal.ZERO
        }
        binding.tvPreviewUnitCost.text =
            "Harga satuan pakai: ${Ingredient.formatUnitCostValue(unitCost)} per $unit"
    }

    private fun showFormError(message: String) {
        if (_binding == null) return
        binding.tvErrorMessage.text = message
        binding.layoutErrorBanner.isVisible = true
    }

    private fun validateBeforeRequest(
        ingredientId: Int,
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        pkgSize: Int,
        pkgPrice: Long,
        minPkg: Int
    ): String? {
        if (name.trim().isEmpty()) return "Nama bahan baku wajib diisi."
        val isDuplicate = InventoryRepository.getAllIngredients().any {
            it.isActive &&
                    it.ingredientId != ingredientId &&
                    it.ingredientName.equals(name.trim(), ignoreCase = true)
        }
        if (isDuplicate) return "Nama bahan baku sudah digunakan."
        if (purchaseUnit.trim().isEmpty() || usageUnit.trim().isEmpty()) {
            return "Satuan pembelian dan satuan penggunaan wajib diisi."
        }
        if (pkgSize <= 0) return "Isi per kemasan harus lebih dari 0."
        if (pkgPrice < 0L) return "Harga per kemasan tidak boleh negatif."
        if (minPkg < 0) return "Batas minimum tidak boleh negatif."
        return null
    }

    private fun submitForm() {
        if (isSubmitting) return
        val item = ingredient ?: return

        val name = binding.etName.text?.toString().orEmpty()
        val purchaseUnit = binding.etPurchaseUnit.text?.toString().orEmpty()
        val usageUnit = binding.etUsageUnit.text?.toString().orEmpty()
        val pkgSize = binding.etPackageSize.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val pkgPrice = binding.etPackagePrice.text?.toString()?.trim()?.toLongOrNull() ?: -1L
        val minPkg = binding.etMinPackages.text?.toString()?.trim()?.toIntOrNull() ?: -1

        val validationError = validateBeforeRequest(
            ingredientId = item.ingredientId,
            name = name,
            purchaseUnit = purchaseUnit,
            usageUnit = usageUnit,
            pkgSize = pkgSize,
            pkgPrice = pkgPrice,
            minPkg = minPkg
        )
        if (validationError != null) {
            showFormError(validationError)
            return
        }

        val appContext = requireContext().applicationContext
        isSubmitting = true
        binding.btnSubmit.isEnabled = false
        binding.btnSubmit.text = "Menyimpan..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = InventoryRepository.updateIngredientToApi(
                    ingredientId = item.ingredientId,
                    name = name,
                    purchaseUnit = purchaseUnit,
                    usageUnit = usageUnit,
                    packageSize = pkgSize,
                    packagePrice = pkgPrice,
                    minimumStockPackages = minPkg,
                    procurementType = selectedProcurement,
                    imagePath = selectedPhotoPath,
                    updateImage = photoModified,
                    context = appContext
                )
                if (_binding == null) return@launch

                when (result) {
                    is RepoResult.Success -> {
                        Toast.makeText(
                            requireContext(),
                            "Perubahan bahan baku berhasil disimpan.",
                            Toast.LENGTH_SHORT
                        ).show()
                        findNavController().navigateUp()
                    }
                    is RepoResult.Error -> showFormError(result.message)
                }
            } finally {
                isSubmitting = false
                _binding?.btnSubmit?.isEnabled = true
                _binding?.btnSubmit?.text = "Simpan Perubahan"
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}