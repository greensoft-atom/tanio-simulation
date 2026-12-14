using DG.Tweening;
using UnityEngine;

public class MaterialAnimation : MonoBehaviour
{
	private Material mat;

	public float duration;

	public Vector2 offset = Vector2.one;

	private void Start()
	{
		mat = GetComponent<Renderer>().material;
		mat.DOOffset(offset, duration).SetEase(Ease.Linear).SetLoops(-1, LoopType.Incremental);
	}
}
