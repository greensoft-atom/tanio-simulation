using UnityEngine;

public class LookAtTargetUi : MonoBehaviour
{
	private RectTransform thisRect;

	[Header("Values")]
	public RectTransform target;

	private void Awake()
	{
		thisRect = GetComponent<RectTransform>();
	}

	private void OnEnable()
	{
		LookAtTarget();
	}

	private void OnDisable()
	{
		thisRect.rotation = Quaternion.identity;
	}

	public void LookAtTarget()
	{
		Vector3 vector = target.position - thisRect.position;
		float num = Mathf.Atan2(vector.y, vector.x);
		thisRect.rotation = Quaternion.Euler(0f, 0f, num * 57.29578f) * Quaternion.Euler(0f, 0f, 90f);
	}
}
